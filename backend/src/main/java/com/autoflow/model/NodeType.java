package com.autoflow.model;

public enum NodeType {
    MANUAL_TRIGGER,
    WEBHOOK_TRIGGER,
    SCHEDULE_TRIGGER,
    HTTP_REQUEST,
    EMAIL_DRAFT,
    AI_TEXT,
    AI_SUMMARIZE,
    TRANSFORM,
    CONDITION,
    APPROVAL;

    public boolean isTrigger() {
        return this == MANUAL_TRIGGER || this == WEBHOOK_TRIGGER || this == SCHEDULE_TRIGGER;
    }
}
