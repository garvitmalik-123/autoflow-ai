package com.autoflow.engine;

import com.autoflow.config.AppProperties;
import java.util.concurrent.CompletableFuture;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/** Publishes "run this execution" jobs. The engine picks them up asynchronously via {@link ExecutionConsumer}. */
@Component
public class ExecutionProducer {

    private final KafkaTemplate<String, String> kafka;
    private final String topic;

    public ExecutionProducer(KafkaTemplate<String, String> kafka, AppProperties props) {
        this.kafka = kafka;
        this.topic = props.kafka().executionTopic();
    }

    /** The execution id is both key (keeps one execution on one partition) and payload. */
    public CompletableFuture<?> send(String executionId) {
        return kafka.send(topic, executionId, executionId);
    }
}
