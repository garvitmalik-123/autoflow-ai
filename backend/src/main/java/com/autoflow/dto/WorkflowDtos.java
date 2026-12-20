package com.autoflow.dto;

import com.autoflow.model.NodeType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class WorkflowDtos {

    private WorkflowDtos() {}

    public record PositionDto(double x, double y) {}

    public record NodeDto(
            @NotBlank @Size(max = 64) @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "must contain only letters, digits, '_' or '-'")
                    String id,
            @NotNull NodeType type,
            @Size(max = 100) String label,
            Map<String, Object> config,
            @Valid PositionDto position) {}

    public record EdgeDto(
            @NotBlank @Size(max = 140) String id,
            @NotBlank @Size(max = 64) String source,
            @NotBlank @Size(max = 64) String target,
            @Size(max = 10) String sourceHandle) {}

    public record WorkflowRequest(
            @NotBlank @Size(max = 100) String name,
            @Size(max = 500) String description,
            boolean active,
            @NotNull @Size(min = 1, max = 50) List<@Valid NodeDto> nodes,
            @NotNull @Size(max = 100) List<@Valid EdgeDto> edges) {}

    public record WorkflowResponse(
            String id,
            String name,
            String description,
            boolean active,
            List<NodeDto> nodes,
            List<EdgeDto> edges,
            String webhookToken,
            Instant createdAt,
            Instant updatedAt) {}

    public record ValidationResult(boolean valid, List<String> errors) {}

    public record RunRequest(Map<String, Object> payload) {}
}
