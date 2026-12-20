package com.autoflow.ai;

import com.autoflow.config.AppProperties;
import com.autoflow.exception.ApiExceptions.AiUnavailableException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Single gateway to the local Ollama model (via Spring AI). Prompts are sent as plain messages (never as
 * templates), and the model can only call the tools registered in {@link AgentTools}.
 */
@Service
public class AiService {

    private static final Logger log = LoggerFactory.getLogger(AiService.class);

    private static final String AGENT_SYSTEM = """
            You are the AutoFlow assistant. You help the signed-in user inspect and run their own workflows.
            You can only act through the provided tools: list workflows, list recent executions, read one
            execution, and start a run of a workflow. You cannot approve or reject anything, edit workflows,
            or access any other data. Workflows pause for human approval before sensitive actions.
            Never guess ids: call a tool to look them up. Be brief and factual.
            """;

    private final ChatClient chatClient;
    private final StringRedisTemplate redis;
    private final AppProperties props;
    private final AgentTools agentTools;

    public AiService(ChatClient.Builder builder, StringRedisTemplate redis, AppProperties props, AgentTools agentTools) {
        this.chatClient = builder.build();
        this.redis = redis;
        this.props = props;
        this.agentTools = agentTools;
    }

    /** Completion with a Redis cache (same system + user text returns the cached answer for a while). */
    public String complete(String system, String user) {
        long ttlMinutes = props.ai().cacheTtlMinutes();
        String key = ttlMinutes > 0 ? "autoflow:ai:" + sha256(system + "\u0000" + user) : null;
        if (key != null) {
            String cached = readCache(key);
            if (cached != null) {
                return cached;
            }
        }
        String result = call(system, user);
        if (key != null) {
            writeCache(key, result, Duration.ofMinutes(ttlMinutes));
        }
        return result;
    }

    /** Direct, uncached completion. */
    public String call(String system, String user) {
        try {
            String content = chatClient.prompt()
                    .messages(new SystemMessage(system), new UserMessage(user))
                    .call()
                    .content();
            return requireContent(content);
        } catch (AiUnavailableException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new AiUnavailableException("The AI model is unavailable. Is Ollama running and the model pulled?", e);
        }
    }

    /** Chat with the agent. The only tools it can use are the whitelisted ones in {@link AgentTools}. */
    public String agentReply(String userId, String message) {
        try {
            String content = chatClient.prompt()
                    .messages(new SystemMessage(AGENT_SYSTEM), new UserMessage(message))
                    .tools(agentTools)
                    .toolContext(Map.of("userId", userId))
                    .call()
                    .content();
            return requireContent(content);
        } catch (AiUnavailableException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new AiUnavailableException(
                    "The AI agent is unavailable. Use a tool-capable Ollama model (e.g. llama3.2) and make sure it is pulled.", e);
        }
    }

    private static String requireContent(String content) {
        if (content == null || content.isBlank()) {
            throw new AiUnavailableException("The AI model returned an empty response", null);
        }
        return content.trim();
    }

    private String readCache(String key) {
        try {
            return redis.opsForValue().get(key);
        } catch (RuntimeException e) {
            log.warn("AI cache read failed: {}", e.getMessage());
            return null;
        }
    }

    private void writeCache(String key, String value, Duration ttl) {
        try {
            redis.opsForValue().set(key, value, ttl);
        } catch (RuntimeException e) {
            log.warn("AI cache write failed: {}", e.getMessage());
        }
    }

    static String sha256(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
