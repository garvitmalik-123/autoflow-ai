package com.autoflow.engine.executors;

import com.autoflow.engine.NodeExecutionContext;
import com.autoflow.engine.NodeExecutor;
import com.autoflow.model.NodeType;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Produces an email draft. Nothing is ever sent, the draft is the node output. */
@Component
public class EmailDraftExecutor implements NodeExecutor {

    @Override
    public Set<NodeType> supports() {
        return Set.of(NodeType.EMAIL_DRAFT);
    }

    @Override
    public Map<String, Object> execute(NodeExecutionContext ctx) {
        Map<String, Object> draft = new LinkedHashMap<>();
        draft.put("to", ctx.requiredText("to").trim());
        draft.put("subject", ctx.requiredText("subject").trim());
        draft.put("body", ctx.requiredText("body"));
        draft.put("status", "DRAFT");
        ctx.info("Email draft created for " + draft.get("to"));
        return draft;
    }
}
