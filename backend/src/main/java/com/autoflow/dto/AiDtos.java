package com.autoflow.dto;

import com.autoflow.dto.WorkflowDtos.WorkflowRequest;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AiDtos {

    private AiDtos() {}

    public record GenerateRequest(@NotBlank @Size(min = 5, max = 1000) String prompt) {}

    public record GenerateResponse(WorkflowRequest workflow) {}

    public record AgentRequest(@NotBlank @Size(max = 2000) String message) {}

    public record AgentResponse(String reply) {}
}
