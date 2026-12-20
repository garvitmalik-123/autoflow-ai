package com.autoflow.engine;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class ExecutionConsumer {

    private static final Logger log = LoggerFactory.getLogger(ExecutionConsumer.class);

    private final WorkflowEngine engine;

    public ExecutionConsumer(WorkflowEngine engine) {
        this.engine = engine;
    }

    @KafkaListener(topics = "${autoflow.kafka.execution-topic}")
    public void onMessage(String executionId) {
        log.debug("Received execution job {}", executionId);
        engine.run(executionId);
    }
}
