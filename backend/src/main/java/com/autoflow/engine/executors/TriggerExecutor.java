package com.autoflow.engine.executors;

import com.autoflow.engine.NodeExecutionContext;
import com.autoflow.engine.NodeExecutor;
import com.autoflow.model.NodeType;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Trigger nodes simply expose the trigger payload to the rest of the workflow. */
@Component
public class TriggerExecutor implements NodeExecutor {

    @Override
    public Set<NodeType> supports() {
        return Set.of(NodeType.MANUAL_TRIGGER, NodeType.WEBHOOK_TRIGGER, NodeType.SCHEDULE_TRIGGER);
    }

    @Override
    public Map<String, Object> execute(NodeExecutionContext ctx) {
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("payload", ctx.execution().getTriggerInput());
        ctx.info("Triggered via " + ctx.execution().getTriggerType());
        return output;
    }
}
