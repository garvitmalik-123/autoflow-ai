package com.autoflow.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TemplateResolverTest {

    private final TemplateResolver resolver = new TemplateResolver(new ObjectMapper());
    private final Map<String, Object> scope = Map.of(
            "trigger", Map.of("name", "Ada"),
            "nodes", Map.of("n2", Map.of("items", List.of(Map.of("title", "First")))));

    @Test
    void resolvesTriggerAndNestedListValues() {
        assertEquals("Hi Ada: First", resolver.resolve("Hi {{trigger.name}}: {{nodes.n2.items.0.title}}", scope));
    }

    @Test
    void appliesFiltersAndHandlesMissingValues() {
        assertEquals("ADA", resolver.resolve("{{trigger.name | upper}}", scope));
        assertEquals("\"a\\\"b\"", resolver.resolve("{{trigger.x | json}}", Map.of("trigger", Map.of("x", "a\"b"))));
        assertEquals("[]", resolver.resolve("[{{trigger.missing}}]", scope));
    }
}
