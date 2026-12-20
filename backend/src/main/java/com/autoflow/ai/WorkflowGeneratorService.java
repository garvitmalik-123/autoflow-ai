package com.autoflow.ai;

import com.autoflow.config.AppProperties;
import com.autoflow.dto.WorkflowDtos.WorkflowRequest;
import com.autoflow.engine.WorkflowValidator;
import com.autoflow.exception.ApiExceptions.WorkflowGenerationException;
import com.autoflow.mapper.WorkflowMapper;
import com.autoflow.model.WorkflowEdge;
import com.autoflow.model.WorkflowNode;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

/**
 * Natural language to workflow. The model only ever produces JSON, which is parsed into the same DTOs the API
 * uses and checked by {@link WorkflowValidator}. Invalid output is fed back to the model for a retry.
 * Nothing the model writes is executed or saved until the user reviews and saves it.
 */
@Service
public class WorkflowGeneratorService {

    private static final Logger log = LoggerFactory.getLogger(WorkflowGeneratorService.class);

    private final AiService ai;
    private final WorkflowValidator validator;
    private final ObjectMapper mapper;
    private final AppProperties props;
    private final String systemPrompt;

    public WorkflowGeneratorService(AiService ai, WorkflowValidator validator, ObjectMapper objectMapper,
                                    AppProperties props) throws IOException {
        this.ai = ai;
        this.validator = validator;
        this.mapper = objectMapper.copy().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        this.props = props;
        String template = read("ai/generator-system.txt");
        this.systemPrompt = template.replace("@@EXAMPLE@@", read("ai/example-workflow.json").trim());
    }

    public WorkflowRequest generate(String userPrompt) {
        int maxAttempts = Math.max(1, props.ai().maxGenerationAttempts());
        String request = "Create a workflow for this request:\n" + userPrompt.trim();
        List<String> lastErrors = List.of("The model did not return a workflow");
        boolean retry = false;

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            String message = retry
                    ? request + "\n\nYour previous answer was rejected for these reasons:\n- "
                    + String.join("\n- ", lastErrors) + "\nReturn the corrected, complete JSON workflow only."
                    : request;
            String raw = ai.call(systemPrompt, message);
            try {
                WorkflowRequest parsed = parse(raw);
                List<WorkflowNode> nodes = new ArrayList<>(WorkflowMapper.toNodes(parsed.nodes()));
                List<WorkflowEdge> edges = new ArrayList<>(withEdgeIds(WorkflowMapper.toEdges(parsed.edges())));
                List<String> errors = validator.validate(nodes, edges);
                if (errors.isEmpty()) {
                    LayoutService.apply(nodes, edges);
                    return new WorkflowRequest(
                            limit(parsed.name(), 100, "AI generated workflow"),
                            limit(parsed.description(), 500, ""),
                            false,
                            WorkflowMapper.toNodeDtos(nodes),
                            WorkflowMapper.toEdgeDtos(edges));
                }
                lastErrors = errors;
            } catch (JsonProcessingException | IllegalArgumentException e) {
                lastErrors = List.of("Not a valid workflow JSON: " + shorten(e.getMessage()));
            }
            log.info("AI workflow attempt {}/{} rejected: {}", attempt, maxAttempts, lastErrors);
            retry = true;
        }
        throw new WorkflowGenerationException(
                "The AI could not produce a valid workflow after " + maxAttempts + " attempts. Try a more specific request.",
                lastErrors);
    }

    private WorkflowRequest parse(String raw) throws JsonProcessingException {
        String json = extractJson(raw);
        WorkflowRequest parsed;
        try {
            parsed = mapper.readValue(json, WorkflowRequest.class);
        } catch (JsonProcessingException e) {
            // small models sometimes forget the quotes around templates: "input": {{nodes.n2.body}}
            String repaired = json.replaceAll("(:\\s*)(\\{\\{[^}]*\\}\\})", "$1\"$2\"");
            parsed = mapper.readValue(repaired, WorkflowRequest.class);
        }
        if (parsed.nodes() == null || parsed.nodes().isEmpty()) {
            throw new IllegalArgumentException("'nodes' is missing or empty");
        }
        return parsed;
    }

    /** Models often wrap JSON in prose or code fences: take everything from the first '{' to the last '}'. */
    static String extractJson(String raw) {
        int start = raw.indexOf('{');
        int end = raw.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw new IllegalArgumentException("no JSON object found in the answer");
        }
        return raw.substring(start, end + 1);
    }

    private static List<WorkflowEdge> withEdgeIds(List<WorkflowEdge> edges) {
        List<WorkflowEdge> result = new ArrayList<>();
        int i = 1;
        for (WorkflowEdge e : edges) {
            if (e.getId() == null || e.getId().isBlank()) {
                e.setId("e" + i);
            }
            result.add(e);
            i++;
        }
        return result;
    }

    private static String limit(String value, int max, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        String trimmed = value.trim();
        return trimmed.length() > max ? trimmed.substring(0, max) : trimmed;
    }

    private static String shorten(String message) {
        if (message == null) {
            return "unknown error";
        }
        String firstLine = message.split("\n", 2)[0];
        return firstLine.length() > 200 ? firstLine.substring(0, 200) : firstLine;
    }

    private static String read(String path) throws IOException {
        return new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8);
    }
}