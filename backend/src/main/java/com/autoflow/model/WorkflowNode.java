package com.autoflow.model;

import java.util.HashMap;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class WorkflowNode {

    private String id;
    private NodeType type;
    private String label;
    private Map<String, Object> config = new HashMap<>();
    private Position position = new Position(0, 0);

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Position {
        private double x;
        private double y;
    }
}
