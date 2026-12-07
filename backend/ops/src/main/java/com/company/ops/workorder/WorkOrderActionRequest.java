package com.company.ops.workorder;import jakarta.validation.constraints.Size;public record WorkOrderActionRequest(@Size(max=1000)String comment,long version){}
