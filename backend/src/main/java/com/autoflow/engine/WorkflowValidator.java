package com.autoflow.engine;

import com.autoflow.config.AppProperties;
import com.autoflow.model.NodeType;
import com.autoflow.model.WorkflowEdge;
import com.autoflow.model.WorkflowNode;
import com.autoflow.util.MapSanitizer;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Component;

/**
 * Single source of truth for what a valid workflow is. Used for user saves and for AI generated workflows.
 *
 * Rules: exactly one trigger, only supported node types, tree-shaped graph (max one incoming edge per node,
 * everything reachable from the trigger), valid configs, template references only to upstream nodes, and
 * every non-GET HTTP request must be preceded by an APPROVAL node (human approval before sensitive actions).
 */
@Component
public class WorkflowValidator {

    private static final Pattern ID = Pattern.compile("^[A-Za-z0-9_-]{1,64}$");
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Set<String> HTTP_METHODS = Set.of("GET", "POST", "PUT", "PATCH", "DELETE");
    private static final Set<String> OPERATORS =
            Set.of("EQUALS", "NOT_EQUALS", "CONTAINS", "GREATER_THAN", "LESS_THAN", "IS_EMPTY", "NOT_EMPTY");
    private static final Set<String> SUMMARY_STYLES = Set.of("paragraph", "bullets");

    private final AppProperties props;

    public WorkflowValidator(AppProperties props) {
        this.props = props;
    }

    public List<String> validate(List<WorkflowNode> nodes, List<WorkflowEdge> edges) {
        List<String> errors = new ArrayList<>();
        if (nodes == null || nodes.isEmpty()) {
            errors.add("Workflow must contain at least one node");
            return errors;
        }
        List<WorkflowEdge> edgeList = edges == null ? List.of() : edges;
        if (nodes.size() > props.engine().maxNodes()) {
            errors.add("Workflow has more than " + props.engine().maxNodes() + " nodes");
        }

        Map<String, WorkflowNode> byId = new LinkedHashMap<>();
        for (WorkflowNode node : nodes) {
            if (node.getId() == null || !ID.matcher(node.getId()).matches()) {
                errors.add("Node id '" + node.getId() + "' is invalid (letters, digits, '_' and '-' only, max 64)");
            } else if (byId.putIfAbsent(node.getId(), node) != null) {
                errors.add("Duplicate node id '" + node.getId() + "'");
            }
            if (node.getType() == null) {
                errors.add("Node '" + node.getId() + "' has no valid type");
            }
        }
        if (!errors.isEmpty()) {
            return errors;
        }

        validateTrigger(nodes, errors);
        Map<String, String> parents = validateEdges(byId, edgeList, errors);
        validateReachability(nodes, edgeList, errors);
        for (WorkflowNode node : nodes) {
            validateConfig(node, errors);
        }
        if (errors.isEmpty()) {
            validateReferences(nodes, parents, errors);
            validateApprovals(nodes, parents, byId, errors);
        }
        return errors;
    }

    private void validateTrigger(List<WorkflowNode> nodes, List<String> errors) {
        long triggers = nodes.stream().filter(n -> n.getType().isTrigger()).count();
        if (triggers == 0) {
            errors.add("Workflow needs a trigger node (manual, webhook or schedule)");
        } else if (triggers > 1) {
            errors.add("Workflow can only have one trigger node");
        }
    }

    private Map<String, String> validateEdges(Map<String, WorkflowNode> byId, List<WorkflowEdge> edges, List<String> errors) {
        Map<String, Integer> incoming = new HashMap<>();
        Map<String, String> parents = new HashMap<>();
        for (WorkflowEdge e : edges) {
            WorkflowNode source = byId.get(e.getSource());
            WorkflowNode target = byId.get(e.getTarget());
            if (source == null || target == null) {
                errors.add("Edge '" + e.getId() + "' connects unknown nodes");
                continue;
            }
            if (source == target) {
                errors.add("Node '" + source.getId() + "' cannot connect to itself");
                continue;
            }
            if (target.getType().isTrigger()) {
                errors.add("Trigger node '" + target.getId() + "' cannot have incoming connections");
            }
            if (source.getType() == NodeType.CONDITION
                    && !"true".equals(e.getSourceHandle()) && !"false".equals(e.getSourceHandle())) {
                errors.add("Edges leaving condition node '" + source.getId() + "' must use the 'true' or 'false' output");
            }
            int count = incoming.merge(target.getId(), 1, Integer::sum);
            if (count > 1) {
                errors.add("Node '" + target.getId() + "' has more than one incoming connection (branches cannot be merged)");
            }
            parents.putIfAbsent(target.getId(), source.getId());
        }
        return parents;
    }

    private void validateReachability(List<WorkflowNode> nodes, List<WorkflowEdge> edges, List<String> errors) {
        WorkflowNode trigger = nodes.stream().filter(n -> n.getType().isTrigger()).findFirst().orElse(null);
        if (trigger == null) {
            return;
        }
        Set<String> seen = new HashSet<>();
        Deque<String> queue = new ArrayDeque<>();
        queue.add(trigger.getId());
        seen.add(trigger.getId());
        while (!queue.isEmpty()) {
            String current = queue.poll();
            for (String next : GraphUtils.successors(edges, current, null)) {
                if (seen.add(next)) {
                    queue.add(next);
                }
            }
        }
        for (WorkflowNode n : nodes) {
            if (!seen.contains(n.getId())) {
                errors.add("Node '" + n.getId() + "' is not connected to the trigger");
            }
        }
    }

    private void validateConfig(WorkflowNode node, List<String> errors) {
        Map<String, Object> cfg = node.getConfig() == null ? Map.of() : node.getConfig();
        String id = node.getId();

        String badKey = MapSanitizer.findInvalidKey(cfg);
        if (badKey != null) {
            errors.add("Node '" + id + "': config key '" + badKey + "' must not contain '.' or start with '$'");
        }
        checkNumber(cfg, "maxRetries", 0, 5, id, errors);
        checkNumber(cfg, "retryDelayMs", 0, 30_000, id, errors);

        switch (node.getType()) {
            case MANUAL_TRIGGER, WEBHOOK_TRIGGER, APPROVAL -> { }
            case SCHEDULE_TRIGGER -> {
                String cron = text(cfg, "cron");
                if (cron == null || !CronExpression.isValidExpression(cron)) {
                    errors.add("Node '" + id + "': 'cron' must be a valid 6-field cron expression (e.g. 0 0 9 * * *)");
                }
            }
            case HTTP_REQUEST -> validateHttp(cfg, id, errors);
            case EMAIL_DRAFT -> {
                require(cfg, "subject", id, errors);
                require(cfg, "body", id, errors);
                String to = require(cfg, "to", id, errors);
                if (to != null && !to.contains("{{") && !EMAIL.matcher(to).matches()) {
                    errors.add("Node '" + id + "': 'to' is not a valid email address");
                }
            }
            case AI_TEXT -> require(cfg, "prompt", id, errors);
            case AI_SUMMARIZE -> {
                require(cfg, "input", id, errors);
                String style = text(cfg, "style");
                if (style != null && !SUMMARY_STYLES.contains(style)) {
                    errors.add("Node '" + id + "': 'style' must be one of " + SUMMARY_STYLES);
                }
                checkNumber(cfg, "maxSentences", 1, 10, id, errors);
            }
            case TRANSFORM -> {
                Object mappings = cfg.get("mappings");
                if (!(mappings instanceof Map<?, ?> m) || m.isEmpty()) {
                    errors.add("Node '" + id + "': 'mappings' must be a non-empty object of key to template");
                } else if (m.values().stream().anyMatch(v -> !(v instanceof String))) {
                    errors.add("Node '" + id + "': every mapping value must be a string template");
                }
            }
            case CONDITION -> {
                require(cfg, "left", id, errors);
                String operator = text(cfg, "operator");
                if (operator == null || !OPERATORS.contains(operator.toUpperCase(Locale.ROOT))) {
                    errors.add("Node '" + id + "': 'operator' must be one of " + OPERATORS);
                } else if (!operator.equalsIgnoreCase("IS_EMPTY") && !operator.equalsIgnoreCase("NOT_EMPTY")) {
                    require(cfg, "right", id, errors);
                }
            }
        }
    }

    private void validateHttp(Map<String, Object> cfg, String id, List<String> errors) {
        String url = require(cfg, "url", id, errors);
        if (url != null && !url.contains("{{")) {
            try {
                URI uri = new URI(url);
                String scheme = uri.getScheme();
                if (uri.getHost() == null || scheme == null
                        || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))) {
                    errors.add("Node '" + id + "': 'url' must be an absolute http(s) URL");
                }
            } catch (URISyntaxException e) {
                errors.add("Node '" + id + "': 'url' is not a valid URL");
            }
        }
        String method = text(cfg, "method");
        if (method != null && !method.contains("{{") && !HTTP_METHODS.contains(method.toUpperCase(Locale.ROOT))) {
            errors.add("Node '" + id + "': 'method' must be one of " + HTTP_METHODS);
        }
        Object headers = cfg.get("headers");
        if (headers != null && !(headers instanceof Map<?, ?>)) {
            errors.add("Node '" + id + "': 'headers' must be an object");
        }
    }

    private void validateReferences(List<WorkflowNode> nodes, Map<String, String> parents, List<String> errors) {
        Set<String> ids = new HashSet<>();
        nodes.forEach(n -> ids.add(n.getId()));
        for (WorkflowNode node : nodes) {
            Set<String> ancestors = ancestors(node.getId(), parents);
            List<String> strings = new ArrayList<>();
            collectStrings(node.getConfig(), strings);
            for (String s : strings) {
                if (TemplateResolver.hasMalformedExpression(s)) {
                    errors.add("Node '" + node.getId() + "': malformed {{ }} expression");
                }
                for (TemplateResolver.Expression expr : TemplateResolver.expressions(s)) {
                    checkExpression(node.getId(), expr, ids, ancestors, errors);
                }
            }
        }
    }

    private void checkExpression(String nodeId, TemplateResolver.Expression expr, Set<String> ids,
            Set<String> ancestors, List<String> errors) {
        String[] parts = expr.path().split("\\.");
        if (expr.filter() != null && !TemplateResolver.FILTERS.contains(expr.filter().toLowerCase(Locale.ROOT))) {
            errors.add("Node '" + nodeId + "': unknown filter '" + expr.filter() + "'");
        }
        if ("trigger".equals(parts[0])) {
            return;
        }
        if (!"nodes".equals(parts[0]) || parts.length < 2) {
            errors.add("Node '" + nodeId + "': invalid reference '{{" + expr.path() + "}}' (use trigger.* or nodes.<nodeId>.*)");
            return;
        }
        String ref = parts[1];
        if (!ids.contains(ref)) {
            errors.add("Node '" + nodeId + "': references unknown node '" + ref + "'");
        } else if (!ancestors.contains(ref)) {
            errors.add("Node '" + nodeId + "': can only reference upstream nodes, but '" + ref + "' does not run before it");
        }
    }

    private void validateApprovals(List<WorkflowNode> nodes, Map<String, String> parents,
            Map<String, WorkflowNode> byId, List<String> errors) {
        for (WorkflowNode node : nodes) {
            if (node.getType() != NodeType.HTTP_REQUEST) {
                continue;
            }
            String method = text(node.getConfig(), "method");
            boolean readOnly = method == null || method.equalsIgnoreCase("GET");
            if (readOnly) {
                continue;
            }
            boolean approved = ancestors(node.getId(), parents).stream()
                    .map(byId::get)
                    .anyMatch(a -> a != null && a.getType() == NodeType.APPROVAL);
            if (!approved) {
                errors.add("Node '" + node.getId() + "' performs a " + method.toUpperCase(Locale.ROOT)
                        + " request and must come after an APPROVAL node");
            }
        }
    }

    private static Set<String> ancestors(String nodeId, Map<String, String> parents) {
        Set<String> result = new HashSet<>();
        String current = parents.get(nodeId);
        while (current != null && result.add(current)) {
            current = parents.get(current);
        }
        return result;
    }

    private static void collectStrings(Object value, List<String> out) {
        if (value instanceof String s) {
            out.add(s);
        } else if (value instanceof Map<?, ?> m) {
            m.values().forEach(v -> collectStrings(v, out));
        } else if (value instanceof Iterable<?> it) {
            it.forEach(v -> collectStrings(v, out));
        }
    }

    private static String text(Map<String, Object> cfg, String key) {
        Object v = cfg == null ? null : cfg.get(key);
        if (v instanceof String s && !s.isBlank()) {
            return s.trim();
        }
        return null;
    }

    private static String require(Map<String, Object> cfg, String key, String nodeId, List<String> errors) {
        String value = text(cfg, key);
        if (value == null) {
            errors.add("Node '" + nodeId + "': '" + key + "' is required");
        }
        return value;
    }

    private static void checkNumber(Map<String, Object> cfg, String key, long min, long max, String nodeId,
            List<String> errors) {
        Object v = cfg.get(key);
        if (v == null) {
            return;
        }
        if (!(v instanceof Number n) || n.longValue() < min || n.longValue() > max) {
            errors.add("Node '" + nodeId + "': '" + key + "' must be a number between " + min + " and " + max);
        }
    }
}
