package com.autoflow.controller;

import com.autoflow.dto.ExecutionDtos.ExecutionSummary;
import com.autoflow.dto.WorkflowDtos.RunRequest;
import com.autoflow.dto.WorkflowDtos.ValidationResult;
import com.autoflow.dto.WorkflowDtos.WorkflowRequest;
import com.autoflow.dto.WorkflowDtos.WorkflowResponse;
import com.autoflow.security.AuthenticatedUser;
import com.autoflow.service.WorkflowService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/workflows")
public class WorkflowController {

    private final WorkflowService service;

    public WorkflowController(WorkflowService service) {
        this.service = service;
    }

    @GetMapping
    public List<WorkflowResponse> list(@AuthenticationPrincipal AuthenticatedUser user) {
        return service.list(user.id());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WorkflowResponse create(@AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody WorkflowRequest request) {
        return service.create(user.id(), request);
    }

    @GetMapping("/{id}")
    public WorkflowResponse get(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable String id) {
        return service.get(user.id(), id);
    }

    @PutMapping("/{id}")
    public WorkflowResponse update(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable String id,
            @Valid @RequestBody WorkflowRequest request) {
        return service.update(user.id(), id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable String id) {
        service.delete(user.id(), id);
    }

    @PostMapping("/validate")
    public ValidationResult validate(@Valid @RequestBody WorkflowRequest request) {
        return service.validate(request);
    }

    @PostMapping("/{id}/execute")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ExecutionSummary execute(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable String id,
            @RequestBody(required = false) RunRequest body) {
        return service.run(user.id(), id, body == null ? null : body.payload());
    }
}
