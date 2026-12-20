package com.autoflow.controller;

import com.autoflow.dto.ExecutionDtos.ApprovalRequest;
import com.autoflow.dto.ExecutionDtos.DashboardStats;
import com.autoflow.dto.ExecutionDtos.ExecutionDetail;
import com.autoflow.dto.ExecutionDtos.ExecutionSummary;
import com.autoflow.dto.ExecutionDtos.LogResponse;
import com.autoflow.dto.ExecutionDtos.PageResponse;
import com.autoflow.model.ExecutionStatus;
import com.autoflow.security.AuthenticatedUser;
import com.autoflow.service.ExecutionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/executions")
public class ExecutionController {

    private final ExecutionService service;

    public ExecutionController(ExecutionService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<ExecutionSummary> list(@AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam(required = false) ExecutionStatus status,
            @RequestParam(required = false) String workflowId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.list(user.id(), status, workflowId, page, size);
    }

    @GetMapping("/stats")
    public DashboardStats stats(@AuthenticationPrincipal AuthenticatedUser user) {
        return service.stats(user.id());
    }

    @GetMapping("/{id}")
    public ExecutionDetail get(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable String id) {
        return service.get(user.id(), id);
    }

    @GetMapping("/{id}/logs")
    public List<LogResponse> logs(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable String id) {
        return service.logs(user.id(), id);
    }

    @PostMapping("/{id}/approve")
    public ExecutionSummary approve(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable String id,
            @Valid @RequestBody(required = false) ApprovalRequest body) {
        return service.approve(user, id, body == null ? null : body.comment());
    }

    @PostMapping("/{id}/reject")
    public ExecutionSummary reject(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable String id,
            @Valid @RequestBody(required = false) ApprovalRequest body) {
        return service.reject(user, id, body == null ? null : body.comment());
    }
}
