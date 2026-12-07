package com.company.ops.access;import jakarta.validation.constraints.*;public record ReviewAccessRequest(boolean approved,@Size(max=500)String comment,long version){}
