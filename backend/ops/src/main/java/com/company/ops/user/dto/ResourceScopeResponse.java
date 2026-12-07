package com.company.ops.user.dto;

import com.company.ops.user.entity.ResourceScope;
import com.company.ops.user.entity.ScopeType;

public record ResourceScopeResponse(Long id, ScopeType type, String value) {
    public static ResourceScopeResponse from(ResourceScope scope){return new ResourceScopeResponse(scope.getId(),scope.getScopeType(),scope.getScopeValue());}
}
