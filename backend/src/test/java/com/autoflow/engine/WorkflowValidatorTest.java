package com.autoflow.engine;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.autoflow.config.AppProperties;
import com.autoflow.model.NodeType;
import com.autoflow.model.WorkflowEdge;
import com.autoflow.model.WorkflowNode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class WorkflowValidatorTest {

    private final WorkflowValidator validator = new WorkflowValidator(new AppProperties(
            new AppProperties.Jwt("x".repeat(32), 60),
            new AppProperties.Cors(List.of()),
            new AppProperties.Kafka("t"),
            new AppProperties.Engine(2, 1000, 30, 600),
            new AppProperties.Http(false, 15, 1000),
            new AppProperties.Ai(60, 3),
            new AppProperties.Scheduler(30000)));

    private static WorkflowNode node(String id, NodeType type, Map<String, Object> config) {
        WorkflowNode n = new WorkflowNode();
        n.setId(id);
        n.setType(type);
        n.setLabel(id);
        n.setConfig(config);
        return n;
    }

    private static WorkflowEdge edge(String from, String to) {
        return new WorkflowEdge(from + "-" + to, from, to, null);
    }

    @Test
    void acceptsFeedbackWorkflowWithApproval() {
        var nodes = List.of(
                node("n1", NodeType.MANUAL_TRIGGER, Map.of()),
                node("n2", NodeType.HTTP_REQUEST, Map.of("url", "https://api.example.com/f", "method", "GET")),
                node("n3", NodeType.AI_SUMMARIZE, Map.of("input", "{{nodes.n2.body}}")),
                node("n4", NodeType.AI_TEXT, Map.of("prompt", "Reply to {{nodes.n3.summary}}")),
                node("n5", NodeType.APPROVAL, Map.of("message", "ok?")),
                node("n6", NodeType.HTTP_REQUEST, Map.of("url", "https://api.example.com/r", "method", "POST")));
        var edges = List.of(edge("n1", "n2"), edge("n2", "n3"), edge("n3", "n4"), edge("n4", "n5"), edge("n5", "n6"));
        assertTrue(validator.validate(nodes, edges).isEmpty());
    }

    @Test
    void rejectsPostWithoutApproval() {
        var nodes = List.of(
                node("n1", NodeType.MANUAL_TRIGGER, Map.of()),
                node("n2", NodeType.HTTP_REQUEST, Map.of("url", "https://api.example.com/r", "method", "POST")));
        assertFalse(validator.validate(nodes, List.of(edge("n1", "n2"))).isEmpty());
    }

    @Test
    void rejectsReferenceToDownstreamNode() {
        var nodes = List.of(
                node("n1", NodeType.MANUAL_TRIGGER, Map.of()),
                node("n2", NodeType.AI_TEXT, Map.of("prompt", "{{nodes.n3.text}}")),
                node("n3", NodeType.AI_TEXT, Map.of("prompt", "hi")));
        assertFalse(validator.validate(nodes, List.of(edge("n1", "n2"), edge("n2", "n3"))).isEmpty());
    }

    @Test
    void rejectsMissingTriggerAndDisconnectedNode() {
        var nodes = List.of(node("n1", NodeType.AI_TEXT, Map.of("prompt", "hi")));
        assertFalse(validator.validate(nodes, List.of()).isEmpty());
    }
}
