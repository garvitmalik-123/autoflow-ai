package com.autoflow.engine.executors;

import com.autoflow.engine.NodeExecutionContext;
import com.autoflow.engine.NodeExecutionException;
import com.autoflow.engine.NodeExecutor;
import com.autoflow.model.NodeType;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/** If/else node. The engine follows the "true" or "false" output depending on {@code result}. */
@Component
public class ConditionExecutor implements NodeExecutor {

    @Override
    public Set<NodeType> supports() {
        return Set.of(NodeType.CONDITION);
    }

    @Override
    public Map<String, Object> execute(NodeExecutionContext ctx) {
        String left = nullToEmpty(ctx.text("left")).trim();
        String right = nullToEmpty(ctx.text("right")).trim();
        String operator = nullToEmpty(ctx.text("operator")).trim().toUpperCase(Locale.ROOT);

        boolean result = switch (operator) {
            case "EQUALS" -> left.equals(right);
            case "NOT_EQUALS" -> !left.equals(right);
            case "CONTAINS" -> left.toLowerCase(Locale.ROOT).contains(right.toLowerCase(Locale.ROOT));
            case "GREATER_THAN" -> compare(left, right) > 0;
            case "LESS_THAN" -> compare(left, right) < 0;
            case "IS_EMPTY" -> left.isEmpty();
            case "NOT_EMPTY" -> !left.isEmpty();
            default -> throw new NodeExecutionException("Unsupported operator: " + operator, false);
        };

        Map<String, Object> output = new LinkedHashMap<>();
        output.put("result", result);
        output.put("left", left);
        output.put("right", right);
        ctx.info("Condition '" + left + "' " + operator + " '" + right + "' is " + result);
        return output;
    }

    private static int compare(String left, String right) {
        try {
            return new BigDecimal(left).compareTo(new BigDecimal(right));
        } catch (NumberFormatException e) {
            throw new NodeExecutionException("GREATER_THAN / LESS_THAN need numeric values, got '" + left + "' and '" + right + "'", false, e);
        }
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
