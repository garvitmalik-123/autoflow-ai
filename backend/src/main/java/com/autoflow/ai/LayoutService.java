package com.autoflow.ai;

import com.autoflow.engine.GraphUtils;
import com.autoflow.model.NodeType;
import com.autoflow.model.WorkflowEdge;
import com.autoflow.model.WorkflowNode;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Places the nodes of an AI generated workflow on the canvas: one column per depth, one row per sibling. */
public final class LayoutService {

    private static final double COLUMN_WIDTH = 300;
    private static final double ROW_HEIGHT = 160;

    private LayoutService() {}

    public static void apply(List<WorkflowNode> nodes, List<WorkflowEdge> edges) {
        Map<String, WorkflowNode> byId = GraphUtils.index(nodes);
        Map<String, Integer> depth = new HashMap<>();
        Map<Integer, Integer> rowsAtDepth = new HashMap<>();

        Deque<String> queue = new ArrayDeque<>();
        for (WorkflowNode node : nodes) {
            if (node.getType() == NodeType.MANUAL_TRIGGER || node.getType().isTrigger()) {
                depth.put(node.getId(), 0);
                queue.add(node.getId());
            }
        }
        while (!queue.isEmpty()) {
            String id = queue.poll();
            place(byId.get(id), depth.get(id), rowsAtDepth);
            for (String next : GraphUtils.successors(edges, id, null)) {
                if (!depth.containsKey(next)) {
                    depth.put(next, depth.get(id) + 1);
                    queue.add(next);
                }
            }
        }
    }

    private static void place(WorkflowNode node, int depth, Map<Integer, Integer> rowsAtDepth) {
        int row = rowsAtDepth.merge(depth, 1, Integer::sum) - 1;
        node.setPosition(new WorkflowNode.Position(80 + depth * COLUMN_WIDTH, 60 + row * ROW_HEIGHT));
    }
}
