package com.autoflow.controller;

import com.autoflow.ai.AiService;
import com.autoflow.ai.WorkflowGeneratorService;
import com.autoflow.dto.AiDtos.AgentRequest;
import com.autoflow.dto.AiDtos.AgentResponse;
import com.autoflow.dto.AiDtos.GenerateRequest;
import com.autoflow.dto.AiDtos.GenerateResponse;
import com.autoflow.security.AuthenticatedUser;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ai")
public class AiController {

    private final WorkflowGeneratorService generator;
    private final AiService ai;

    public AiController(WorkflowGeneratorService generator, AiService ai) {
        this.generator = generator;
        this.ai = ai;
    }

    /** Returns a validated workflow draft. It is not saved: the user reviews it in the editor first. */
    @PostMapping("/generate-workflow")
    public GenerateResponse generate(@Valid @RequestBody GenerateRequest request) {
        return new GenerateResponse(generator.generate(request.prompt()));
    }

    @PostMapping("/agent")
    public AgentResponse agent(@AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody AgentRequest request) {
        return new AgentResponse(ai.agentReply(user.id(), request.message()));
    }
}
