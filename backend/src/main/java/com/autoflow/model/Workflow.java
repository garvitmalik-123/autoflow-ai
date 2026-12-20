package com.autoflow.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Getter
@Setter
@NoArgsConstructor
@Document("workflows")
public class Workflow {

    @Id
    private String id;

    @Indexed
    private String userId;

    private String name;
    private String description;

    /** Active workflows react to webhooks and schedules. */
    private boolean active;

    private List<WorkflowNode> nodes = new ArrayList<>();
    private List<WorkflowEdge> edges = new ArrayList<>();

    @Indexed(unique = true, sparse = true)
    private String webhookToken;

    private Instant lastScheduledRun;
    private Instant createdAt;
    private Instant updatedAt;
}
