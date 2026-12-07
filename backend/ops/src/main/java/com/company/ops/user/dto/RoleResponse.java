package com.company.ops.user.dto;

import com.company.ops.user.entity.Role;
import java.util.Set;
import java.util.TreeSet;

public record RoleResponse(Long id, String code, String name, Set<String> permissions) {
    public static RoleResponse from(Role role) {
        return new RoleResponse(role.getId(), role.getCode(), role.getName(), role.getPermissions().stream()
                .map(permission -> permission.getCode())
                .collect(java.util.stream.Collectors.toCollection(TreeSet::new)));
    }
}
