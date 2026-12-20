package com.autoflow.model;

public enum ExecutionStatus {
    PENDING,
    RUNNING,
    WAITING_APPROVAL,
    SUCCESS,
    FAILED,
    REJECTED;

    public boolean isTerminal() {
        return this == SUCCESS || this == FAILED || this == REJECTED;
    }
}
