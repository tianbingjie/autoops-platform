package com.company.ops.monitoring;
import jakarta.validation.constraints.Size;
import java.time.Instant;
public record AlertActionRequest(@Size(max=500)String comment,Instant until){}
