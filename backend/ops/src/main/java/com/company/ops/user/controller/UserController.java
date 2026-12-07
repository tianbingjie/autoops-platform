package com.company.ops.user.controller;

import com.company.ops.user.dto.UpdateUserStatusRequest;
import com.company.ops.user.dto.UserResponse;
import com.company.ops.user.dto.UpdateUserRolesRequest;
import com.company.ops.user.service.UserService;
import com.company.ops.audit.service.AuditService;
import com.company.ops.common.exception.ApiException;
import com.company.ops.user.entity.UserStatus;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.core.Authentication;
import org.springframework.http.HttpStatus;
import com.company.ops.user.dto.ResourceScopeRequest;
import com.company.ops.user.dto.ResourceScopeResponse;
import com.company.ops.user.service.ResourceScopeService;
import java.util.List;
import com.company.ops.common.dto.PageResponse;

@RestController
@RequestMapping("/api/users")
public class UserController {
    private final UserService userService;
    private final AuditService auditService;
    private final ResourceScopeService resourceScopeService;

    public UserController(UserService userService, AuditService auditService, ResourceScopeService resourceScopeService) {
        this.userService = userService;
        this.auditService = auditService;
        this.resourceScopeService = resourceScopeService;
    }

    @GetMapping
    public PageResponse<UserResponse> list(Pageable pageable) {
        return PageResponse.from(userService.list(pageable));
    }

    @GetMapping("/{id}")
    public UserResponse get(@PathVariable Long id) {
        return userService.get(id);
    }

    @PatchMapping("/{id}/status")
    public UserResponse updateStatus(@PathVariable Long id, @Valid @RequestBody UpdateUserStatusRequest request,
                                     Authentication authentication, HttpServletRequest servletRequest) {
        UserResponse current = userService.get(id);
        if (authentication.getName().equals(current.username()) && request.status() == UserStatus.DISABLED) {
            throw new ApiException(HttpStatus.CONFLICT, "不能禁用当前登录账号");
        }
        UserResponse updated = userService.updateStatus(id, request.status());
        auditService.record(authentication.getName(), servletRequest.getRemoteAddr(), "USER_STATUS_CHANGE",
                "USER", id.toString(), "SUCCESS", "status=" + request.status());
        return updated;
    }

    @PatchMapping("/{id}/roles")
    public UserResponse updateRoles(@PathVariable Long id, @Valid @RequestBody UpdateUserRolesRequest request,
                                    Authentication authentication, HttpServletRequest servletRequest) {
        UserResponse updated = userService.updateRoles(id, request.roles());
        auditService.record(authentication.getName(), servletRequest.getRemoteAddr(), "USER_ROLES_CHANGE",
                "USER", id.toString(), "SUCCESS", "roles=" + updated.roles());
        return updated;
    }

    @GetMapping("/{id}/scopes")
    public List<ResourceScopeResponse> listScopes(@PathVariable Long id) {
        return resourceScopeService.list(userService.get(id).username());
    }

    @PatchMapping("/{id}/scopes")
    public List<ResourceScopeResponse> replaceScopes(@PathVariable Long id,
            @Valid @RequestBody ResourceScopeRequest request, Authentication authentication,
            HttpServletRequest servletRequest) {
        List<ResourceScopeResponse> scopes=resourceScopeService.replace(id,request);
        auditService.record(authentication.getName(),servletRequest.getRemoteAddr(),"USER_SCOPES_CHANGE","USER",
                id.toString(),"SUCCESS","scopeCount="+scopes.size());
        return scopes;
    }
}
