package com.autoflow.dto;

import com.autoflow.dto.WorkflowDtos.EdgeDto;
import com.autoflow.dto.WorkflowDtos.NodeDto;
import com.autoflow.model.ExecutionStatus;
import com.autoflow.model.TriggerType;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class ExecutionDtos {

    private ExecutionDtos() {}

    public record ExecutionSummary(
            String id,
            String workflowId,
            String workflowName,
            TriggerType triggerType,
            ExecutionStatus status,
            Instant createdAt,
            Instant startedAt,
            Instant finishedAt,
            String error) {}

    public record ExecutionDetail(
            String id,
            String workflowId,
            String workflowName,
            TriggerType triggerType,
            ExecutionStatus status,
            Instant createdAt,
            Instant startedAt,
            Instant finishedAt,
            String error,
            Map<String, Object> triggerInput,
            Map<String, Object> nodeOutputs,
            List<NodeDto> nodes,
            List<EdgeDto> edges,
            String awaitingApprovalNodeId,
            String approvalMessage) {}

    public record LogResponse(String id, String nodeId, String level, String message, Instant timestamp) {}

    public record ApprovalRequest(@Size(max = 500) String comment) {}

    public record PageResponse<T>(List<T> items, int page, int size, long totalElements, int totalPages) {}

    public record DashboardStats(
            long workflows, long executions, long success, long failed, long running, long waitingApproval) {}

    /** Message pushed over WebSocket on /topic/executions/{id}. */
    public record ExecutionEvent(
            String type,
            String executionId,
            String logId,
            String nodeId,
            String level,
            String message,
            ExecutionStatus status,
            Instant timestamp) {}
}
