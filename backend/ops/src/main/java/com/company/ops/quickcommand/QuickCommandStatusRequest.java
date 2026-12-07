package com.company.ops.quickcommand;
import jakarta.validation.constraints.Min;
public record QuickCommandStatusRequest(boolean enabled,@Min(0)long version){}
