package com.autoflow.engine;

public class NodeExecutionException extends RuntimeException {

    private final boolean retryable;

    public NodeExecutionException(String message, boolean retryable) {
        super(message);
        this.retryable = retryable;
    }

    public NodeExecutionException(String message, boolean retryable, Throwable cause) {
        super(message, cause);
        this.retryable = retryable;
    }

    public boolean isRetryable() {
        return retryable;
    }
}
