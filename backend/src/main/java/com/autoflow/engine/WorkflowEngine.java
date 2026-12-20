package com.autoflow.engine;

import com.autoflow.config.AppProperties;
import com.autoflow.model.Execution;
import com.autoflow.model.ExecutionStatus;
import com.autoflow.model.NodeType;
import com.autoflow.model.WorkflowNode;
import com.autoflow.repository.ExecutionRepository;
import com.autoflow.service.ExecutionLogService;
import com.autoflow.util.MapSanitizer;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Runs a persisted execution breadth-first. State (outputs and the queue of pending nodes) is saved after
 * every node, so an execution can pause for human approval and resume later, or survive a restart.
 */
@Service
public class WorkflowEngine {

    private static final Logger log = LoggerFactory.getLogger(WorkflowEngine.class);
    private static final int MAX_RETRIES_LIMIT = 5;
    private static final long MAX_DELAY_MS = 30_000;

    private final ExecutionRepository executions;
    private final ExecutionLogService logs;
    private final RedisLockService locks;
    private final TemplateResolver resolver;
    private final AppProperties props;
    private final Map<NodeType, NodeExecutor> executors = new EnumMap<>(NodeType.class);

    public WorkflowEngine(ExecutionRepository executions, ExecutionLogService logs, RedisLockService locks,
            TemplateResolver resolver, AppProperties props, List<NodeExecutor> nodeExecutors) {
        this.executions = executions;
        this.logs = logs;
        this.locks = locks;
        this.resolver = resolver;
        this.props = props;
        for (NodeExecutor executor : nodeExecutors) {
            for (NodeType type : executor.supports()) {
                this.executors.put(type, executor);
            }
        }
    }

    /** Entry point used by the Kafka consumer. Safe to call twice for the same execution. */
    public void run(String executionId) {
        String lockKey = "execution:" + executionId;
        String token = locks.tryLock(lockKey, Duration.ofSeconds(props.engine().lockTtlSeconds()));
        if (token == null) {
            log.info("Execution {} is already being processed, skipping duplicate job", executionId);
            return;
        }
        try {
            process(executionId);
        } catch (RuntimeException e) {
            log.error("Engine failed for execution {}", executionId, e);
        } finally {
            locks.unlock(lockKey, token);
        }
    }

    private void process(String executionId) {
        Execution ex = executions.findById(executionId).orElse(null);
        if (ex == null || ex.getStatus().isTerminal() || ex.getStatus() == ExecutionStatus.WAITING_APPROVAL) {
            return;
        }

        boolean firstRun = ex.getStartedAt() == null;
        ex.setStatus(ExecutionStatus.RUNNING);
        if (firstRun) {
            ex.setStartedAt(Instant.now());
        }
        ex.setError(null);
        ex = executions.save(ex);
        logs.publishStatus(ex);
        logs.info(ex.getId(), null, firstRun ? "Execution started" : "Execution resumed");

        Map<String, WorkflowNode> byId = GraphUtils.index(ex.getNodes());
        Deque<String> queue = new ArrayDeque<>(ex.getPendingNodeIds());
        WorkflowNode current = null;
        try {
            while (!queue.isEmpty()) {
                String nodeId = queue.pollFirst();
                current = byId.get(nodeId);
                if (current == null) {
                    throw new NodeExecutionException("Node '" + nodeId + "' not found in workflow", false);
                }
                if (current.getType() == NodeType.APPROVAL) {
                    pauseForApproval(ex, current, queue);
                    return;
                }
                Map<String, Object> output = runNode(ex, current);
                ex.getNodeOutputs().put(current.getId(), output);
                queue.addAll(GraphUtils.next(ex.getEdges(), current, output));
                ex.setPendingNodeIds(new ArrayList<>(queue));
                ex = executions.save(ex);
            }
            succeed(ex);
        } catch (NodeExecutionException e) {
            fail(ex, current, e.getMessage());
        } catch (RuntimeException e) {
            log.error("Unexpected error in execution {}", ex.getId(), e);
            fail(ex, current, "Unexpected error: " + e.getMessage());
        }
    }

    private Map<String, Object> runNode(Execution ex, WorkflowNode node) {
        NodeExecutor executor = executors.get(node.getType());
        if (executor == null) {
            throw new NodeExecutionException("No executor for node type " + node.getType(), false);
        }
        int maxRetries = (int) clamp(longConfig(node, "maxRetries", props.engine().defaultRetries()), 0, MAX_RETRIES_LIMIT);
        long baseDelay = clamp(longConfig(node, "retryDelayMs", props.engine().retryDelayMs()), 0, MAX_DELAY_MS);
        String name = node.getLabel() + " (" + node.getType() + ")";

        for (int attempt = 0; ; attempt++) {
            logs.info(ex.getId(), node.getId(),
                    attempt == 0 ? "Running " + name : "Retry " + attempt + "/" + maxRetries + " for " + name);
            try {
                Map<String, Object> scope = new HashMap<>();
                scope.put("trigger", ex.getTriggerInput() == null ? Map.of() : ex.getTriggerInput());
                scope.put("nodes", ex.getNodeOutputs() == null ? Map.of() : ex.getNodeOutputs());
                Map<String, Object> output = executor.execute(new NodeExecutionContext(ex, node, scope, resolver, logs));
                logs.info(ex.getId(), node.getId(), "Completed " + node.getLabel());
                return MapSanitizer.sanitize(output);
            } catch (NodeExecutionException e) {
                if (!e.isRetryable() || attempt >= maxRetries) {
                    throw e;
                }
                backoff(ex, node, e.getMessage(), baseDelay, attempt);
            } catch (RuntimeException e) {
                if (attempt >= maxRetries) {
                    throw new NodeExecutionException(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage(), false, e);
                }
                backoff(ex, node, e.getMessage(), baseDelay, attempt);
            }
        }
    }

    private void backoff(Execution ex, WorkflowNode node, String reason, long baseDelay, int attempt) {
        long delay = Math.min(MAX_DELAY_MS, baseDelay << attempt);
        logs.warn(ex.getId(), node.getId(), "Failed: " + reason + " - retrying in " + delay + " ms");
        try {
            Thread.sleep(delay);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new NodeExecutionException("Execution interrupted", false, ie);
        }
    }

    private void pauseForApproval(Execution ex, WorkflowNode node, Deque<String> remaining) {
        Map<String, Object> scope = new HashMap<>();
        scope.put("trigger", ex.getTriggerInput());
        scope.put("nodes", ex.getNodeOutputs());
        Object configured = node.getConfig() == null ? null : node.getConfig().get("message");
        String message = configured instanceof String s && !s.isBlank()
                ? resolver.resolve(s, scope)
                : "Approval required to continue";

        ex.setStatus(ExecutionStatus.WAITING_APPROVAL);
        ex.setAwaitingApprovalNodeId(node.getId());
        ex.setApprovalMessage(message);
        ex.setPendingNodeIds(new ArrayList<>(remaining));
        ex = executions.save(ex);
        logs.warn(ex.getId(), node.getId(), "Waiting for human approval: " + message);
        logs.publishStatus(ex);
    }

    private void succeed(Execution ex) {
        ex.setStatus(ExecutionStatus.SUCCESS);
        ex.setPendingNodeIds(new ArrayList<>());
        ex.setFinishedAt(Instant.now());
        ex = executions.save(ex);
        logs.info(ex.getId(), null, "Execution finished successfully");
        logs.publishStatus(ex);
    }

    private void fail(Execution ex, WorkflowNode node, String message) {
        ex.setStatus(ExecutionStatus.FAILED);
        ex.setError(message);
        ex.setPendingNodeIds(new ArrayList<>());
        ex.setFinishedAt(Instant.now());
        ex = executions.save(ex);
        logs.error(ex.getId(), node == null ? null : node.getId(), "Execution failed: " + message);
        logs.publishStatus(ex);
    }

    private static long longConfig(WorkflowNode node, String key, long defaultValue) {
        Object v = node.getConfig() == null ? null : node.getConfig().get(key);
        return v instanceof Number n ? n.longValue() : defaultValue;
    }

    private static long clamp(long value, long min, long max) {
        return Math.max(min, Math.min(max, value));
    }
}
