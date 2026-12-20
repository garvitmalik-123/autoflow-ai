package com.autoflow.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class WorkflowEdge {

    private String id;
    private String source;
    private String target;
    /** "true" / "false" for CONDITION nodes, otherwise null. */
    private String sourceHandle;
}
