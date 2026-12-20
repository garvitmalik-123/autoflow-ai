package com.autoflow.model;

import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Getter
@Setter
@NoArgsConstructor
@Document("execution_logs")
public class ExecutionLog {

    @Id
    private String id;

    @Indexed
    private String executionId;

    private String nodeId;
    private String level;
    private String message;
    private Instant timestamp;
}
