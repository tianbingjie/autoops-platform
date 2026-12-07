package com.company.ops.task.dto;

import com.company.ops.task.entity.HostResultStatus;
import com.company.ops.task.entity.JobHostResult;
import java.time.Instant;

public record HostResultResponse(String assetCode, HostResultStatus status, boolean changed,
                                 String summary, Instant finishedAt) {
    public static HostResultResponse from(JobHostResult result) {
        return new HostResultResponse(result.getAssetCode(), result.getStatus(), result.isChanged(),
                result.getSummary(), result.getFinishedAt());
    }
}
