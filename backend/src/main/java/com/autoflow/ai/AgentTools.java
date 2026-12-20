package com.autoflow.ai;

import com.autoflow.model.Execution;
import com.autoflow.model.ExecutionStatus;
import com.autoflow.model.TriggerType;
import com.autoflow.model.Workflow;
import com.autoflow.repository.ExecutionLogRepository;
import com.autoflow.repository.ExecutionRepository;
import com.autoflow.repository.WorkflowRepository;
import com.autoflow.service.ExecutionService;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

/**
 * The complete, whitelisted tool set of the AI agent. Every tool is scoped to the calling user (taken from the
 * server-side ToolContext, never from model output) and none can approve, delete, edit or run arbitrary code.
 */
@Component
public class AgentTools {

    private final WorkflowRepository workflows;
    private final ExecutionRepository executions;
    private final ExecutionLogRepository logs;
    private final ExecutionService executionService;

    public AgentTools(WorkflowRepository workflows, ExecutionRepository executions, ExecutionLogRepository logs,
            ExecutionService executionService) {
        this.workflows = workflows;
        this.executions = executions;
        this.logs = logs;
        this.executionService = executionService;
    }

    @Tool(description = "List the current user's workflows (id, name, active flag, number of nodes).")
    public List<Map<String, Object>> listWorkflows(ToolContext context) {
        String userId = userId(context);
        List<Map<String, Object>> result = new ArrayList<>();
        for (Workflow w : workflows.findByUserIdOrderByUpdatedAtDesc(userId)) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", w.getId());
            row.put("name", w.getName());
            row.put("active", w.isActive());
            row.put("nodes", w.getNodes().size());
            result.add(row);
        }
        return result;
    }

    @Tool(description = "List the current user's 10 most recent workflow executions with their status.")
    public List<Map<String, Object>> recentExecutions(ToolContext context) {
        String userId = userId(context);
        List<Map<String, Object>> result = new ArrayList<>();
        var page = executions.findByUserId(userId, PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt")));
        for (Execution e : page.getContent()) {
            result.add(summary(e));
        }
        return result;
    }

    @Tool(description = "Get the status, error and the last log lines of one execution of the current user.")
    public Map<String, Object> getExecution(@ToolParam(description = "The execution id") String executionId,
            ToolContext context) {
        String userId = userId(context);
        return executions.findByIdAndUserId(executionId, userId).map(e -> {
            Map<String, Object> row = summary(e);
            row.put("error", e.getError());
            List<String> lines = logs.findByExecutionIdOrderByTimestampAsc(e.getId()).stream()
                    .map(l -> "[" + l.getLevel() + "] " + l.getMessage())
                    .toList();
            row.put("logs", lines.subList(Math.max(0, lines.size() - 15), lines.size()));
            return row;
        }).orElseGet(() -> Map.of("error", "Execution not found"));
    }

    @Tool(description = "Start a run of one of the current user's workflows. Workflows pause for human approval before "
            + "sensitive actions, and this tool cannot approve anything.")
    public Map<String, Object> runWorkflow(@ToolParam(description = "The workflow id") String workflowId,
            ToolContext context) {
        String userId = userId(context);
        return workflows.findByIdAndUserId(workflowId, userId).map(w -> {
            Execution e = executionService.queue(w, TriggerType.MANUAL, Map.of("startedBy", "ai-agent"));
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("executionId", e.getId());
            row.put("status", ExecutionStatus.PENDING.name());
            return row;
        }).orElseGet(() -> Map.of("error", "Workflow not found"));
    }

    private static Map<String, Object> summary(Execution e) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", e.getId());
        row.put("workflow", e.getWorkflowName());
        row.put("status", e.getStatus().name());
        row.put("createdAt", String.valueOf(e.getCreatedAt()));
        return row;
    }

    private static String userId(ToolContext context) {
        Object id = context == null ? null : context.getContext().get("userId");
        if (!(id instanceof String s) || s.isBlank()) {
            throw new IllegalStateException("Tool called without an authenticated user");
        }
        return s;
    }
}
