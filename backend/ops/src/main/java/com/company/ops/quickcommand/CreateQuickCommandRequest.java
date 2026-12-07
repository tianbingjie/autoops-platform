package com.company.ops.quickcommand;
import jakarta.validation.constraints.*;
public record CreateQuickCommandRequest(@NotBlank @Size(max=120)String name,@NotBlank @Size(max=500)String description,@NotBlank @Size(max=500)String command,@NotBlank @Size(max=500)String workingDirectory,@Min(10)@Max(60)int timeoutSeconds,boolean shared){}
