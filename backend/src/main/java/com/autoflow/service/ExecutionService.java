package com.autoflow.service;

import com.autoflow.dto.ExecutionDtos.DashboardStats;
import com.autoflow.dto.ExecutionDtos.ExecutionDetail;
import com.autoflow.dto.ExecutionDtos.ExecutionSummary;
import com.autoflow.dto.ExecutionDtos.LogResponse;
import com.autoflow.dto.ExecutionDtos.PageResponse;
import com.autoflow.engine.ExecutionProducer;
import com.autoflow.engine.GraphUtils;
import com.autoflow.exception.ApiExceptions.InvalidStateException;
import com.autoflow.exception.ApiExceptions.ResourceNotFoundException;
import com.autoflow.mapper.WorkflowMapper;
import com.autoflow.model.Execution;
import com.autoflow.model.ExecutionStatus;
import com.autoflow.model.TriggerType;
import com.autoflow.model.Workflow;
import com.autoflow.model.WorkflowNode;
import com.autoflow.repository.ExecutionLogRepository;
import com.autoflow.repository.ExecutionRepository;
import com.autoflow.repository.WorkflowRepository;
import com.autoflow.security.AuthenticatedUser;
import com.autoflow.util.MapSanitizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

@Service
public class ExecutionService {

    private static final Logger log = LoggerFactory.getLogger(ExecutionService.class);

    private final ExecutionRepository executions;
    private final ExecutionLogRepository logRepository;
    private final WorkflowRepository workflows;
    private final ExecutionProducer producer;
    private final ExecutionLogService logs;

    public ExecutionService(ExecutionRepository executions, ExecutionLogRepository logRepository,
            WorkflowRepository workflows, ExecutionProducer producer, ExecutionLogService logs) {
        this.executions = executions;
        this.logRepository = logRepository;
        this.workflows = workflows;
        this.producer = producer;
        this.logs = logs;
    }

    /** Creates an execution and hands it to Kafka. The engine runs it asynchronously. */
    public Execution queue(Workflow workflow, TriggerType triggerType, Map<String, Object> payload) {
        WorkflowNode trigger = workflow.getNodes().stream()
                .filter(n -> n.getType().isTrigger())
                .findFirst()
                .orElseThrow(() -> new InvalidStateException("Workflow has no trigger node"));

        Execution ex = new Execution();
        ex.setUserId(workflow.getUserId());
        ex.setWorkflowId(workflow.getId());
        ex.setWorkflowName(workflow.getName());
        ex.setTriggerType(triggerType);
        ex.setStatus(ExecutionStatus.PENDING);
        ex.setTriggerInput(MapSanitizer.sanitize(payload));
        ex.setNodes(new ArrayList<>(workflow.getNodes()));
        ex.setEdges(new ArrayList<>(workflow.getEdges()));
        ex.setPendingNodeIds(new ArrayList<>(List.of(trigger.getId())));
        ex.setCreatedAt(Instant.now());
        ex = executions.save(ex);

        logs.info(ex.getId(), null, "Execution queued (" + triggerType + ")");
        logs.publishStatus(ex);
        send(ex.getId());
        return ex;
    }

    public PageResponse<ExecutionSummary> list(String userId, ExecutionStatus status, String workflowId, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<Execution> result;
        if (workflowId != null && status != null) {
            result = executions.findByUserIdAndWorkflowIdAndStatus(userId, workflowId, status, pageable);
        } else if (workflowId != null) {
            result = executions.findByUserIdAndWorkflowId(userId, workflowId, pageable);
        } else if (status != null) {
            result = executions.findByUserIdAndStatus(userId, status, pageable);
        } else {
            result = executions.findByUserId(userId, pageable);
        }
        return new PageResponse<>(result.getContent().stream().map(ExecutionService::toSummary).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    public ExecutionDetail get(String userId, String id) {
        return toDetail(findOwned(userId, id));
    }

    public List<LogResponse> logs(String userId, String id) {
        findOwned(userId, id);
        return logRepository.findByExecutionIdOrderByTimestampAsc(id).stream()
                .map(l -> new LogResponse(l.getId(), l.getNodeId(), l.getLevel(), l.getMessage(), l.getTimestamp()))
                .toList();
    }

    public ExecutionSummary approve(AuthenticatedUser user, String id, String comment) {
        Execution ex = findAwaitingApproval(user.id(), id);
        String nodeId = ex.getAwaitingApprovalNodeId();

        Map<String, Object> output = new LinkedHashMap<>();
        output.put("approved", true);
        output.put("decidedBy", user.email());
        output.put("comment", comment == null ? "" : comment);
        output.put("decidedAt", Instant.now().toString());
        ex.getNodeOutputs().put(nodeId, output);

        List<String> pending = new ArrayList<>(GraphUtils.successors(ex.getEdges(), nodeId, null));
        pending.addAll(ex.getPendingNodeIds());
        ex.setPendingNodeIds(pending);
        ex.setAwaitingApprovalNodeId(null);
        ex.setApprovalMessage(null);
        ex.setStatus(ExecutionStatus.PENDING);
        ex = executions.save(ex);

        logs.info(ex.getId(), nodeId, "Approved by " + user.email() + (comment == null || comment.isBlank() ? "" : ": " + comment));
        logs.publishStatus(ex);
        send(ex.getId());
        return toSummary(ex);
    }

    public ExecutionSummary reject(AuthenticatedUser user, String id, String comment) {
        Execution ex = findAwaitingApproval(user.id(), id);
        String nodeId = ex.getAwaitingApprovalNodeId();

        Map<String, Object> output = new LinkedHashMap<>();
        output.put("approved", false);
        output.put("decidedBy", user.email());
        output.put("comment", comment == null ? "" : comment);
        output.put("decidedAt", Instant.now().toString());
        ex.getNodeOutputs().put(nodeId, output);

        ex.setStatus(ExecutionStatus.REJECTED);
        ex.setAwaitingApprovalNodeId(null);
        ex.setApprovalMessage(null);
        ex.setPendingNodeIds(new ArrayList<>());
        ex.setFinishedAt(Instant.now());
        ex = executions.save(ex);

        logs.warn(ex.getId(), nodeId, "Rejected by " + user.email() + (comment == null || comment.isBlank() ? "" : ": " + comment));
        logs.publishStatus(ex);
        return toSummary(ex);
    }

    public DashboardStats stats(String userId) {
        return new DashboardStats(
                workflows.countByUserId(userId),
                executions.countByUserId(userId),
                executions.countByUserIdAndStatus(userId, ExecutionStatus.SUCCESS),
                executions.countByUserIdAndStatus(userId, ExecutionStatus.FAILED),
                executions.countByUserIdAndStatus(userId, ExecutionStatus.RUNNING)
                        + executions.countByUserIdAndStatus(userId, ExecutionStatus.PENDING),
                executions.countByUserIdAndStatus(userId, ExecutionStatus.WAITING_APPROVAL));
    }

    private void send(String executionId) {
        try {
            producer.send(executionId).whenComplete((result, error) -> {
                if (error != null) {
                    markEnqueueFailure(executionId, error);
                }
            });
        } catch (RuntimeException e) {
            markEnqueueFailure(executionId, e);
        }
    }

    private void markEnqueueFailure(String executionId, Throwable error) {
        log.error("Could not publish execution {} to Kafka", executionId, error);
        executions.findById(executionId).ifPresent(ex -> {
            if (!ex.getStatus().isTerminal()) {
                ex.setStatus(ExecutionStatus.FAILED);
                ex.setError("Could not enqueue execution: message broker unavailable");
                ex.setFinishedAt(Instant.now());
                ex = executions.save(ex);
                logs.error(ex.getId(), null, ex.getError());
                logs.publishStatus(ex);
            }
        });
    }

    private Execution findOwned(String userId, String id) {
        return executions.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Execution not found"));
    }

    private Execution findAwaitingApproval(String userId, String id) {
        Execution ex = findOwned(userId, id);
        if (ex.getStatus() != ExecutionStatus.WAITING_APPROVAL || ex.getAwaitingApprovalNodeId() == null) {
            throw new InvalidStateException("Execution is not waiting for approval");
        }
        return ex;
    }

    static ExecutionSummary toSummary(Execution ex) {
        return new ExecutionSummary(ex.getId(), ex.getWorkflowId(), ex.getWorkflowName(), ex.getTriggerType(),
                ex.getStatus(), ex.getCreatedAt(), ex.getStartedAt(), ex.getFinishedAt(), ex.getError());
    }

    private static ExecutionDetail toDetail(Execution ex) {
        return new ExecutionDetail(ex.getId(), ex.getWorkflowId(), ex.getWorkflowName(), ex.getTriggerType(),
                ex.getStatus(), ex.getCreatedAt(), ex.getStartedAt(), ex.getFinishedAt(), ex.getError(),
                ex.getTriggerInput(), ex.getNodeOutputs(), WorkflowMapper.toNodeDtos(ex.getNodes()),
                WorkflowMapper.toEdgeDtos(ex.getEdges()), ex.getAwaitingApprovalNodeId(), ex.getApprovalMessage());
    }
}
