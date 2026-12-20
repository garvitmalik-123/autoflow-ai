package com.autoflow.engine;

import com.autoflow.model.Execution;
import com.autoflow.model.WorkflowNode;
import com.autoflow.service.ExecutionLogService;
import java.util.Map;

public record NodeExecutionContext(
        Execution execution,
        WorkflowNode node,
        Map<String, Object> scope,
        TemplateResolver resolver,
        ExecutionLogService logs) {

    public Map<String, Object> config() {
        return node.getConfig();
    }

    /** The config value with {{ }} expressions resolved, or null when absent / not a string. */
    public String text(String key) {
        Object value = config().get(key);
        if (!(value instanceof String s)) {
            return null;
        }
        try {
            return resolver.resolve(s, scope);
        } catch (IllegalArgumentException e) {
            throw new NodeExecutionException("Invalid template in '" + key + "': " + e.getMessage(), false, e);
        }
    }

    public String requiredText(String key) {
        String value = text(key);
        if (value == null || value.isBlank()) {
            throw new NodeExecutionException("Config '" + key + "' is empty after resolving its template", false);
        }
        return value;
    }

    public String resolve(String template) {
        try {
            return resolver.resolve(template, scope);
        } catch (IllegalArgumentException e) {
            throw new NodeExecutionException("Invalid template: " + e.getMessage(), false, e);
        }
    }

    public int intValue(String key, int defaultValue) {
        return config().get(key) instanceof Number n ? n.intValue() : defaultValue;
    }

    public void info(String message) {
        logs.log(execution.getId(), node.getId(), "INFO", message);
    }
}
