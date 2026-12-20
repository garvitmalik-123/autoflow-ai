package com.autoflow.mapper;

import com.autoflow.dto.WorkflowDtos.EdgeDto;
import com.autoflow.dto.WorkflowDtos.NodeDto;
import com.autoflow.dto.WorkflowDtos.PositionDto;
import com.autoflow.dto.WorkflowDtos.WorkflowResponse;
import com.autoflow.model.Workflow;
import com.autoflow.model.WorkflowEdge;
import com.autoflow.model.WorkflowNode;
import java.util.LinkedHashMap;
import java.util.List;

public final class WorkflowMapper {

    private WorkflowMapper() {}

    public static WorkflowNode toNode(NodeDto dto) {
        WorkflowNode node = new WorkflowNode();
        node.setId(dto.id() == null ? null : dto.id().trim());
        node.setType(dto.type());
        String label = dto.label() == null ? "" : dto.label().trim();
        node.setLabel(label.isEmpty() && dto.type() != null ? dto.type().name() : label);
        node.setConfig(dto.config() == null ? new LinkedHashMap<>() : new LinkedHashMap<>(dto.config()));
        PositionDto p = dto.position();
        node.setPosition(p == null ? new WorkflowNode.Position(0, 0) : new WorkflowNode.Position(p.x(), p.y()));
        return node;
    }

    public static WorkflowEdge toEdge(EdgeDto dto) {
        String handle = dto.sourceHandle() == null || dto.sourceHandle().isBlank() ? null : dto.sourceHandle().trim();
        return new WorkflowEdge(dto.id(), dto.source(), dto.target(), handle);
    }

    public static NodeDto toDto(WorkflowNode node) {
        WorkflowNode.Position p = node.getPosition();
        return new NodeDto(
                node.getId(),
                node.getType(),
                node.getLabel(),
                node.getConfig(),
                p == null ? new PositionDto(0, 0) : new PositionDto(p.getX(), p.getY()));
    }

    public static EdgeDto toDto(WorkflowEdge edge) {
        return new EdgeDto(edge.getId(), edge.getSource(), edge.getTarget(), edge.getSourceHandle());
    }

    public static List<WorkflowNode> toNodes(List<NodeDto> dtos) {
        return dtos == null ? List.of() : dtos.stream().map(WorkflowMapper::toNode).toList();
    }

    public static List<WorkflowEdge> toEdges(List<EdgeDto> dtos) {
        return dtos == null ? List.of() : dtos.stream().map(WorkflowMapper::toEdge).toList();
    }

    public static List<NodeDto> toNodeDtos(List<WorkflowNode> nodes) {
        return nodes.stream().map(WorkflowMapper::toDto).toList();
    }

    public static List<EdgeDto> toEdgeDtos(List<WorkflowEdge> edges) {
        return edges.stream().map(WorkflowMapper::toDto).toList();
    }

    public static WorkflowResponse toResponse(Workflow wf) {
        return new WorkflowResponse(
                wf.getId(),
                wf.getName(),
                wf.getDescription(),
                wf.isActive(),
                toNodeDtos(wf.getNodes()),
                toEdgeDtos(wf.getEdges()),
                wf.getWebhookToken(),
                wf.getCreatedAt(),
                wf.getUpdatedAt());
    }
}
