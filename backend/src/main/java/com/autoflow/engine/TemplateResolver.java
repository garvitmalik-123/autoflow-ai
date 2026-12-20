package com.autoflow.engine;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Resolves {{ expressions }} against the execution scope. Only read access to the scope is possible,
 * there is no expression language and no code execution.
 *
 * Supported: {{trigger.field}}, {{nodes.nodeId.field.0.sub}} and the filters json, upper, lower, trim,
 * e.g. {{nodes.n3.text | json}}.
 */
@Component
public class TemplateResolver {

    public static final Set<String> FILTERS = Set.of("json", "upper", "lower", "trim");

    private static final Pattern EXPRESSION =
            Pattern.compile("\\{\\{\\s*([A-Za-z0-9_\\-.]+)\\s*(?:\\|\\s*([A-Za-z]+)\\s*)?\\}\\}");

    public record Expression(String path, String filter) {}

    private final ObjectMapper mapper;

    public TemplateResolver(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public String resolve(String template, Map<String, Object> scope) {
        if (template == null) {
            return null;
        }
        Matcher m = EXPRESSION.matcher(template);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            Object value = lookup(m.group(1), scope);
            String replacement = render(value, m.group(2));
            m.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        m.appendTail(out);
        return out.toString();
    }

    public Object lookup(String path, Map<String, Object> scope) {
        Object current = scope;
        for (String segment : path.split("\\.")) {
            if (current instanceof Map<?, ?> map) {
                current = map.get(segment);
            } else if (current instanceof List<?> list && segment.matches("\\d+")) {
                int index = Integer.parseInt(segment);
                current = index < list.size() ? list.get(index) : null;
            } else {
                return null;
            }
            if (current == null) {
                return null;
            }
        }
        return current;
    }

    /** All expressions found in the text (used by the validator). */
    public static List<Expression> expressions(String text) {
        List<Expression> result = new ArrayList<>();
        if (text == null) {
            return result;
        }
        Matcher m = EXPRESSION.matcher(text);
        while (m.find()) {
            result.add(new Expression(m.group(1), m.group(2)));
        }
        return result;
    }

    /** True when the text contains "{{" that is not part of a well-formed expression. */
    public static boolean hasMalformedExpression(String text) {
        if (text == null) {
            return false;
        }
        int opens = 0;
        int idx = 0;
        while ((idx = text.indexOf("{{", idx)) >= 0) {
            opens++;
            idx += 2;
        }
        return opens != expressions(text).size();
    }

    private String render(Object value, String filter) {
        String normalized = filter == null ? null : filter.toLowerCase(Locale.ROOT);
        if (normalized != null && !FILTERS.contains(normalized)) {
            throw new IllegalArgumentException("Unknown template filter: " + filter);
        }
        if ("json".equals(normalized)) {
            try {
                return mapper.writeValueAsString(value == null ? "" : value);
            } catch (JsonProcessingException e) {
                throw new IllegalArgumentException("Value cannot be converted to JSON", e);
            }
        }
        String text = stringify(value);
        if (normalized == null) {
            return text;
        }
        return switch (normalized) {
            case "upper" -> text.toUpperCase(Locale.ROOT);
            case "lower" -> text.toLowerCase(Locale.ROOT);
            default -> text.trim();
        };
    }

    private String stringify(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof String s) {
            return s;
        }
        if (value instanceof Map<?, ?> || value instanceof Collection<?>) {
            try {
                return mapper.writeValueAsString(value);
            } catch (JsonProcessingException e) {
                return String.valueOf(value);
            }
        }
        return String.valueOf(value);
    }
}
