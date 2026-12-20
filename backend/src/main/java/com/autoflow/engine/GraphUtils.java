package com.autoflow.engine;

import com.autoflow.model.NodeType;
import com.autoflow.model.WorkflowEdge;
import com.autoflow.model.WorkflowNode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class GraphUtils {

    private GraphUtils() {}

    public static Map<String, WorkflowNode> index(List<WorkflowNode> nodes) {
        Map<String, WorkflowNode> byId = new LinkedHashMap<>();
        for (WorkflowNode n : nodes) {
            byId.put(n.getId(), n);
        }
        return byId;
    }

    /** Targets of the edges leaving a node. When handle is not null only edges from that handle are followed. */
    public static List<String> successors(List<WorkflowEdge> edges, String nodeId, String handle) {
        List<String> result = new ArrayList<>();
        for (WorkflowEdge e : edges) {
            if (Objects.equals(e.getSource(), nodeId) && (handle == null || handle.equals(e.getSourceHandle()))) {
                result.add(e.getTarget());
            }
        }
        return result;
    }

    /** Next nodes to run after a node finished. CONDITION nodes follow the "true" or "false" handle. */
    public static List<String> next(List<WorkflowEdge> edges, WorkflowNode node, Map<String, Object> output) {
        if (node.getType() == NodeType.CONDITION) {
            boolean result = Boolean.TRUE.equals(output.get("result"));
            return successors(edges, node.getId(), result ? "true" : "false");
        }
        return successors(edges, node.getId(), null);
    }

    /** child id to parent id. Workflows are trees (max one incoming edge per node), validated on save. */
    public static Map<String, String> parents(List<WorkflowEdge> edges) {
        Map<String, String> parents = new HashMap<>();
        for (WorkflowEdge e : edges) {
            parents.putIfAbsent(e.getTarget(), e.getSource());
        }
        return parents;
    }
}
