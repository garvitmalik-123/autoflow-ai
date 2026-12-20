package com.autoflow.util;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * MongoDB rejects map keys that contain '.' or start with '$', and documents are size-limited.
 * Everything coming from outside (webhook payloads, HTTP responses, node outputs) goes through here.
 */
public final class MapSanitizer {

    public static final int MAX_STRING_LENGTH = 100_000;

    private MapSanitizer() {}

    public static Map<String, Object> sanitize(Map<?, ?> input) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (input == null) {
            return out;
        }
        for (Map.Entry<?, ?> e : input.entrySet()) {
            out.put(safeKey(String.valueOf(e.getKey())), sanitizeValue(e.getValue()));
        }
        return out;
    }

    public static Object sanitizeValue(Object value) {
        if (value == null || value instanceof Boolean || value instanceof Number) {
            return value;
        }
        if (value instanceof String s) {
            return s.length() > MAX_STRING_LENGTH ? s.substring(0, MAX_STRING_LENGTH) + "...[truncated]" : s;
        }
        if (value instanceof Map<?, ?> m) {
            return sanitize(m);
        }
        if (value instanceof Collection<?> c) {
            List<Object> list = new ArrayList<>(c.size());
            for (Object item : c) {
                list.add(sanitizeValue(item));
            }
            return list;
        }
        return String.valueOf(value);
    }

    /** Returns the first key that MongoDB would reject, or null when all keys are safe. */
    public static String findInvalidKey(Object value) {
        if (value instanceof Map<?, ?> m) {
            for (Map.Entry<?, ?> e : m.entrySet()) {
                String key = String.valueOf(e.getKey());
                if (key.contains(".") || key.startsWith("$")) {
                    return key;
                }
                String nested = findInvalidKey(e.getValue());
                if (nested != null) {
                    return nested;
                }
            }
        } else if (value instanceof Collection<?> c) {
            for (Object item : c) {
                String nested = findInvalidKey(item);
                if (nested != null) {
                    return nested;
                }
            }
        }
        return null;
    }

    private static String safeKey(String key) {
        String k = key.replace('.', '_');
        return k.startsWith("$") ? "_" + k.substring(1) : k;
    }
}
