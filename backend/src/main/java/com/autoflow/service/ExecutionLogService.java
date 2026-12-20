package com.autoflow.service;

import com.autoflow.dto.ExecutionDtos.ExecutionEvent;
import com.autoflow.model.Execution;
import com.autoflow.model.ExecutionLog;
import com.autoflow.repository.ExecutionLogRepository;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

/** Persists execution logs and pushes them in real time to /topic/executions/{id}. */
@Service
public class ExecutionLogService {

    private static final Logger log = LoggerFactory.getLogger(ExecutionLogService.class);
    private static final int MAX_MESSAGE_LENGTH = 2000;

    private final ExecutionLogRepository repository;
    private final SimpMessagingTemplate messaging;

    public ExecutionLogService(ExecutionLogRepository repository, SimpMessagingTemplate messaging) {
        this.repository = repository;
        this.messaging = messaging;
    }

    public void log(String executionId, String nodeId, String level, String message) {
        ExecutionLog entry = new ExecutionLog();
        entry.setExecutionId(executionId);
        entry.setNodeId(nodeId);
        entry.setLevel(level);
        entry.setMessage(truncate(message));
        entry.setTimestamp(Instant.now());
        ExecutionLog saved = repository.save(entry);
        publish(new ExecutionEvent("LOG", executionId, saved.getId(), nodeId, level, saved.getMessage(), null,
                saved.getTimestamp()));
    }

    public void info(String executionId, String nodeId, String message) {
        log(executionId, nodeId, "INFO", message);
    }

    public void warn(String executionId, String nodeId, String message) {
        log(executionId, nodeId, "WARN", message);
    }

    public void error(String executionId, String nodeId, String message) {
        log(executionId, nodeId, "ERROR", message);
    }

    public void publishStatus(Execution execution) {
        publish(new ExecutionEvent("STATUS", execution.getId(), null, null, null, null, execution.getStatus(),
                Instant.now()));
    }

    private void publish(ExecutionEvent event) {
        try {
            messaging.convertAndSend("/topic/executions/" + event.executionId(), event);
        } catch (RuntimeException e) {
            log.warn("Could not push WebSocket event for execution {}: {}", event.executionId(), e.getMessage());
        }
    }

    private static String truncate(String message) {
        if (message == null) {
            return "";
        }
        return message.length() > MAX_MESSAGE_LENGTH ? message.substring(0, MAX_MESSAGE_LENGTH) + "..." : message;
    }
}
