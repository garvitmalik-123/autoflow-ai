package com.autoflow.engine.executors;

import com.autoflow.config.AppProperties;
import com.autoflow.engine.NodeExecutionContext;
import com.autoflow.engine.NodeExecutionException;
import com.autoflow.engine.NodeExecutor;
import com.autoflow.engine.UrlGuard;
import com.autoflow.model.NodeType;
import com.autoflow.util.MapSanitizer;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class HttpRequestExecutor implements NodeExecutor {

    private static final Set<String> METHODS = Set.of("GET", "POST", "PUT", "PATCH", "DELETE");
    private static final Set<String> METHODS_WITH_BODY = Set.of("POST", "PUT", "PATCH");

    private final HttpClient client;
    private final UrlGuard urlGuard;
    private final ObjectMapper mapper;
    private final Duration timeout;
    private final int maxResponseBytes;

    public HttpRequestExecutor(AppProperties props, UrlGuard urlGuard, ObjectMapper mapper) {
        this.timeout = Duration.ofSeconds(props.http().timeoutSeconds());
        this.maxResponseBytes = props.http().maxResponseBytes();
        this.urlGuard = urlGuard;
        this.mapper = mapper;
        this.client = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public Set<NodeType> supports() {
        return Set.of(NodeType.HTTP_REQUEST);
    }

    @Override
    public Map<String, Object> execute(NodeExecutionContext ctx) {
        URI uri = parseUri(ctx.requiredText("url").trim());
        urlGuard.check(uri);

        String method = ctx.text("method");
        method = method == null || method.isBlank() ? "GET" : method.trim().toUpperCase(Locale.ROOT);
        if (!METHODS.contains(method)) {
            throw new NodeExecutionException("HTTP method not allowed: " + method, false);
        }

        HttpRequest.Builder builder = HttpRequest.newBuilder(uri).timeout(timeout);
        boolean hasContentType = applyHeaders(ctx, builder);

        if (METHODS_WITH_BODY.contains(method)) {
            String body = ctx.text("body");
            if (!hasContentType) {
                builder.header("Content-Type", "application/json");
            }
            builder.method(method, HttpRequest.BodyPublishers.ofString(body == null ? "" : body));
        } else {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        }

        ctx.info(method + " " + uri.getScheme() + "://" + uri.getHost() + (uri.getPath() == null ? "" : uri.getPath()));
        HttpResponse<InputStream> response = send(builder.build());
        return toOutput(response);
    }

    private HttpResponse<InputStream> send(HttpRequest request) {
        try {
            return client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        } catch (IOException e) {
            throw new NodeExecutionException("HTTP call failed: " + e.getMessage(), true, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new NodeExecutionException("HTTP call interrupted", false, e);
        }
    }

    private Map<String, Object> toOutput(HttpResponse<InputStream> response) {
        String body;
        boolean truncated;
        try (InputStream in = response.body()) {
            byte[] bytes = in.readNBytes(maxResponseBytes + 1);
            truncated = bytes.length > maxResponseBytes;
            int length = Math.min(bytes.length, maxResponseBytes);
            body = new String(bytes, 0, length, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new NodeExecutionException("Failed to read HTTP response: " + e.getMessage(), true, e);
        }

        int status = response.statusCode();
        if (status < 200 || status >= 300) {
            boolean retryable = status == 408 || status == 429 || status >= 500;
            String snippet = body.length() > 200 ? body.substring(0, 200) + "..." : body;
            throw new NodeExecutionException("HTTP " + status + " response: " + snippet, retryable);
        }

        Map<String, Object> output = new LinkedHashMap<>();
        output.put("status", status);
        output.put("body", body);
        output.put("truncated", truncated);
        String trimmed = body.trim();
        if (!truncated && (trimmed.startsWith("{") || trimmed.startsWith("["))) {
            try {
                output.put("json", MapSanitizer.sanitizeValue(mapper.readValue(trimmed, Object.class)));
            } catch (IOException ignored) {
                // body is not valid JSON, keep the raw text only
            }
        }
        return output;
    }

    private boolean applyHeaders(NodeExecutionContext ctx, HttpRequest.Builder builder) {
        boolean hasContentType = false;
        if (ctx.config().get("headers") instanceof Map<?, ?> headers) {
            for (Map.Entry<?, ?> entry : headers.entrySet()) {
                String name = String.valueOf(entry.getKey());
                String value = ctx.resolve(String.valueOf(entry.getValue()));
                try {
                    builder.header(name, value);
                } catch (IllegalArgumentException e) {
                    throw new NodeExecutionException("Header not allowed: " + name, false, e);
                }
                if (name.equalsIgnoreCase("Content-Type")) {
                    hasContentType = true;
                }
            }
        }
        return hasContentType;
    }

    private static URI parseUri(String url) {
        try {
            return new URI(url);
        } catch (URISyntaxException e) {
            throw new NodeExecutionException("Invalid URL: " + url, false, e);
        }
    }
}
