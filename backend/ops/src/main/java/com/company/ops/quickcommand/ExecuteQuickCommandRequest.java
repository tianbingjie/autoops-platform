package com.company.ops.quickcommand;
import com.company.ops.schedule.FailurePolicy;import jakarta.validation.constraints.*;import java.util.List;
public record ExecuteQuickCommandRequest(@NotBlank @Size(max=500)String command,@NotBlank @Size(max=500)String workingDirectory,@Min(10)@Max(60)int timeoutSeconds,@NotEmpty @Size(max=200)List<@NotNull Long> assetIds,@NotBlank @Size(min=5,max=500)String reason,@Size(max=100)String ticketNo,@Min(1)@Max(100)int maxConcurrency,@Min(1)@Max(200)int batchSize,@NotNull FailurePolicy failurePolicy,@Min(0)@Max(5)int retryCount){}
