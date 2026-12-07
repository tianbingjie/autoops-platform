package com.company.ops.task.entity;

public enum JobStatus {
    PENDING_APPROVAL,
    APPROVED,
    REJECTED,
    QUEUED,
    RUNNING,
    CANCEL_REQUESTED,
    SUCCEEDED,
    PARTIAL,
    FAILED,
    CANCELED,
    TIMED_OUT;

    public boolean isTerminal() {
        return this == REJECTED || this == SUCCEEDED || this == PARTIAL || this == FAILED
                || this == CANCELED || this == TIMED_OUT;
    }
}
