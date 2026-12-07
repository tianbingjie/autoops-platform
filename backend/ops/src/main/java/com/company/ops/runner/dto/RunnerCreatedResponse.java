package com.company.ops.runner.dto;

public record RunnerCreatedResponse(Long id, String name, String poolName, String token) {
    @Override
    public String toString() {
        return "RunnerCreatedResponse[id=" + id + ", name=" + name + ", poolName=" + poolName + ", token=***]";
    }
}
