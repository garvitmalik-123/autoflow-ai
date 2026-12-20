package com.autoflow.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Getter
@Setter
@NoArgsConstructor
@Document("executions")
@CompoundIndex(name = "user_created", def = "{'userId': 1, 'createdAt': -1}")
public class Execution {

    @Id
    private String id;

    @Version
    private Long version;

    private String userId;
    private String workflowId;
    private String workflowName;

    private TriggerType triggerType;
    private ExecutionStatus status = ExecutionStatus.PENDING;

    private Map<String, Object> triggerInput = new HashMap<>();
    private Map<String, Object> nodeOutputs = new HashMap<>();

    /** Nodes still to be run (BFS queue). Persisted so runs survive restarts and approvals. */
    private List<String> pendingNodeIds = new ArrayList<>();

    private String awaitingApprovalNodeId;
    private String approvalMessage;

    /** Snapshot of the workflow at start time, so edits never affect a running execution. */
    private List<WorkflowNode> nodes = new ArrayList<>();
    private List<WorkflowEdge> edges = new ArrayList<>();

    private String error;
    private Instant createdAt;
    private Instant startedAt;
    private Instant finishedAt;
}
