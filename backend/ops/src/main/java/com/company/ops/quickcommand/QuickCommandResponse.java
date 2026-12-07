package com.company.ops.quickcommand;
import java.time.Instant;
public record QuickCommandResponse(Long id,String name,String description,String command,String workingDirectory,int timeoutSeconds,boolean shared,boolean enabled,String createdBy,long version,Instant createdAt){static QuickCommandResponse from(QuickCommand q){return new QuickCommandResponse(q.getId(),q.getName(),q.getDescription(),q.getCommandText(),q.getWorkingDirectory(),q.getTimeoutSeconds(),q.isShared(),q.isEnabled(),q.getCreatedBy(),q.getVersion(),q.getCreatedAt());}}
