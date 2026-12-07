package com.company.ops.user.dto;

import com.company.ops.user.entity.User;
import com.company.ops.user.entity.UserStatus;
import java.time.Instant;
import java.util.Set;
import java.util.TreeSet;

public record UserResponse(
        Long id,
        String username,
        String email,
        Set<String> roles,
        UserStatus status,
        Instant createdAt,
        Instant updatedAt
) {
    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(), user.getUsername(), user.getEmail(), user.getRoles().stream()
                        .map(role -> role.getCode()).collect(java.util.stream.Collectors.toCollection(TreeSet::new)),
                user.getStatus(), user.getCreatedAt(), user.getUpdatedAt());
    }
}
