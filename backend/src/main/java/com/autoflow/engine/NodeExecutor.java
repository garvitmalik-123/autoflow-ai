package com.autoflow.engine;

import com.autoflow.model.NodeType;
import java.util.Map;
import java.util.Set;

/** Strategy for running one kind of node. Add a new node type by adding an implementation. */
public interface NodeExecutor {

    Set<NodeType> supports();

    /** @return the node output, available to downstream nodes as {{nodes.<id>.<key>}} */
    Map<String, Object> execute(NodeExecutionContext context);
}
