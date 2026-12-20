package com.autoflow.engine.executors;

import com.autoflow.engine.NodeExecutionContext;
import com.autoflow.engine.NodeExecutionException;
import com.autoflow.engine.NodeExecutor;
import com.autoflow.model.NodeType;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Builds a new object from templates: {"mappings": {"title": "{{nodes.n2.json.name | upper}}"}}. */
@Component
public class TransformExecutor implements NodeExecutor {

    @Override
    public Set<NodeType> supports() {
        return Set.of(NodeType.TRANSFORM);
    }

    @Override
    public Map<String, Object> execute(NodeExecutionContext ctx) {
        if (!(ctx.config().get("mappings") instanceof Map<?, ?> mappings) || mappings.isEmpty()) {
            throw new NodeExecutionException("Config 'mappings' must be a non-empty object", false);
        }
        Map<String, Object> output = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : mappings.entrySet()) {
            output.put(String.valueOf(entry.getKey()), ctx.resolve(String.valueOf(entry.getValue())));
        }
        ctx.info("Transformed " + output.size() + " field(s)");
        return output;
    }
}
