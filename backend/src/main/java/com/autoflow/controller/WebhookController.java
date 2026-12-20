package com.autoflow.controller;

import com.autoflow.exception.ApiExceptions.ResourceNotFoundException;
import com.autoflow.model.Execution;
import com.autoflow.model.TriggerType;
import com.autoflow.model.Workflow;
import com.autoflow.repository.WorkflowRepository;
import com.autoflow.service.ExecutionService;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Public endpoint: the unguessable token in the URL identifies the workflow. Only active workflows respond. */
@RestController
@RequestMapping("/api/webhooks")
public class WebhookController {

    private final WorkflowRepository workflows;
    private final ExecutionService executionService;

    public WebhookController(WorkflowRepository workflows, ExecutionService executionService) {
        this.workflows = workflows;
        this.executionService = executionService;
    }

    @PostMapping("/{token}")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, String> receive(@PathVariable String token,
            @RequestBody(required = false) Map<String, Object> payload) {
        Workflow workflow = workflows.findByWebhookToken(token)
                .filter(Workflow::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Webhook not found"));
        Execution execution = executionService.queue(workflow, TriggerType.WEBHOOK, payload);
        return Map.of("executionId", execution.getId(), "status", execution.getStatus().name());
    }
}
