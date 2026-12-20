package com.autoflow.service;

import com.autoflow.dto.ExecutionDtos.ExecutionSummary;
import com.autoflow.dto.WorkflowDtos.ValidationResult;
import com.autoflow.dto.WorkflowDtos.WorkflowRequest;
import com.autoflow.dto.WorkflowDtos.WorkflowResponse;
import com.autoflow.engine.WorkflowValidator;
import com.autoflow.exception.ApiExceptions.ResourceNotFoundException;
import com.autoflow.exception.ApiExceptions.WorkflowValidationException;
import com.autoflow.mapper.WorkflowMapper;
import com.autoflow.model.Execution;
import com.autoflow.model.NodeType;
import com.autoflow.model.TriggerType;
import com.autoflow.model.Workflow;
import com.autoflow.model.WorkflowEdge;
import com.autoflow.model.WorkflowNode;
import com.autoflow.repository.WorkflowRepository;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class WorkflowService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final WorkflowRepository repository;
    private final WorkflowValidator validator;
    private final ExecutionService executionService;

    public WorkflowService(WorkflowRepository repository, WorkflowValidator validator, ExecutionService executionService) {
        this.repository = repository;
        this.validator = validator;
        this.executionService = executionService;
    }

    public List<WorkflowResponse> list(String userId) {
        return repository.findByUserIdOrderByUpdatedAtDesc(userId).stream().map(WorkflowMapper::toResponse).toList();
    }

    public WorkflowResponse get(String userId, String id) {
        return WorkflowMapper.toResponse(findOwned(userId, id));
    }

    public WorkflowResponse create(String userId, WorkflowRequest request) {
        Workflow workflow = new Workflow();
        workflow.setUserId(userId);
        workflow.setCreatedAt(Instant.now());
        apply(workflow, request);
        return WorkflowMapper.toResponse(repository.save(workflow));
    }

    public WorkflowResponse update(String userId, String id, WorkflowRequest request) {
        Workflow workflow = findOwned(userId, id);
        apply(workflow, request);
        return WorkflowMapper.toResponse(repository.save(workflow));
    }

    public void delete(String userId, String id) {
        repository.delete(findOwned(userId, id));
    }

    public ValidationResult validate(WorkflowRequest request) {
        List<String> errors = validator.validate(WorkflowMapper.toNodes(request.nodes()), WorkflowMapper.toEdges(request.edges()));
        return new ValidationResult(errors.isEmpty(), errors);
    }

    /** Manual run (also used to test webhook / schedule workflows). */
    public ExecutionSummary run(String userId, String id, Map<String, Object> payload) {
        Workflow workflow = findOwned(userId, id);
        Execution execution = executionService.queue(workflow, TriggerType.MANUAL, payload);
        return ExecutionService.toSummary(execution);
    }

    public Workflow findOwned(String userId, String id) {
        return repository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Workflow not found"));
    }

    private void apply(Workflow workflow, WorkflowRequest request) {
        List<WorkflowNode> nodes = WorkflowMapper.toNodes(request.nodes());
        List<WorkflowEdge> edges = WorkflowMapper.toEdges(request.edges());
        List<String> errors = validator.validate(nodes, edges);
        if (!errors.isEmpty()) {
            throw new WorkflowValidationException(errors);
        }

        workflow.setName(request.name().trim());
        workflow.setDescription(request.description() == null ? "" : request.description().trim());
        workflow.setNodes(nodes);
        workflow.setEdges(edges);

        boolean hasWebhook = nodes.stream().anyMatch(n -> n.getType() == NodeType.WEBHOOK_TRIGGER);
        if (!hasWebhook) {
            workflow.setWebhookToken(null);
        } else if (workflow.getWebhookToken() == null) {
            workflow.setWebhookToken(newToken());
        }

        if (request.active() && !workflow.isActive()) {
            workflow.setLastScheduledRun(Instant.now()); // schedules start counting from activation
        }
        workflow.setActive(request.active());
        workflow.setUpdatedAt(Instant.now());
    }

    private static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
