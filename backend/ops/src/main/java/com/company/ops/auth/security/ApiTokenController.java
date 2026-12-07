package com.company.ops.auth.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/api-tokens")
public class ApiTokenController {
    private final ApiTokenService service;

    public ApiTokenController(ApiTokenService service) { this.service = service; }

    @GetMapping
    public List<ApiTokenResponse> list(Authentication authentication) {
        return service.list(authentication.getName());
    }

    @GetMapping("/available-permissions")
    public Set<String> availablePermissions(Authentication authentication) {
        Set<String> permissions = new TreeSet<>();
        authentication.getAuthorities().forEach(authority -> {
            String value = authority.getAuthority();
            if (!value.startsWith("ROLE_") && !value.equals("INTERACTIVE_LOGIN")) permissions.add(value);
        });
        return permissions;
    }

    @PostMapping
    public CreatedApiTokenResponse create(@Valid @RequestBody CreateApiTokenRequest request,
                                          Authentication authentication, HttpServletRequest servletRequest) {
        return service.create(request, authentication.getName(), servletRequest.getRemoteAddr());
    }

    @DeleteMapping("/{id}")
    public ApiTokenResponse revoke(@PathVariable Long id, Authentication authentication,
                                   HttpServletRequest servletRequest) {
        return service.revoke(id, authentication.getName(), servletRequest.getRemoteAddr());
    }
}
