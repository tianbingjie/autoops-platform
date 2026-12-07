package com.company.ops.auth.controller;

import com.company.ops.auth.dto.AuthResponse;
import com.company.ops.auth.dto.LoginRequest;
import com.company.ops.auth.dto.RegisterRequest;
import com.company.ops.auth.service.AuthService;
import com.company.ops.user.dto.UserResponse;
import com.company.ops.user.service.UserService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.beans.factory.annotation.Value;
import com.company.ops.common.exception.ApiException;
import org.springframework.http.HttpStatus;
import com.company.ops.audit.service.AuditService;
import jakarta.servlet.http.HttpServletRequest;
import com.company.ops.auth.service.LoginAttemptService;
import org.springframework.security.core.AuthenticationException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;
    private final UserService userService;
    private final boolean registrationEnabled;
    private final AuditService auditService;
    private final LoginAttemptService loginAttemptService;

    public AuthController(AuthService authService, UserService userService,
                          AuditService auditService,
                          LoginAttemptService loginAttemptService,
                          @Value("${app.auth.registration-enabled:false}") boolean registrationEnabled) {
        this.authService = authService;
        this.userService = userService;
        this.registrationEnabled = registrationEnabled;
        this.auditService = auditService;
        this.loginAttemptService = loginAttemptService;
    }

    @PostMapping("/register")
    public AuthResponse register(@Valid @RequestBody RegisterRequest request, HttpServletRequest servletRequest) {
        if (!registrationEnabled) {
            throw new ApiException(HttpStatus.FORBIDDEN, "自助注册未开放，请联系管理员");
        }
        AuthResponse response = authService.register(request);
        auditService.record(response.user().username(), servletRequest.getRemoteAddr(), "AUTH_REGISTER",
                "USER", response.user().id().toString(), "SUCCESS", null);
        return response;
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest servletRequest) {
        String key = servletRequest.getRemoteAddr() + ":" + request.username().trim().toLowerCase();
        loginAttemptService.check(key);
        try {
            AuthResponse response = authService.login(request);
            loginAttemptService.succeeded(key);
            auditService.record(response.user().username(), servletRequest.getRemoteAddr(), "AUTH_LOGIN",
                    "USER", response.user().id().toString(), "SUCCESS", null);
            return response;
        } catch (AuthenticationException exception) {
            loginAttemptService.failed(key);
            auditService.record(request.username().trim(), servletRequest.getRemoteAddr(), "AUTH_LOGIN",
                    "USER", request.username().trim(), "FAILED", "invalid credentials");
            throw exception;
        }
    }

    @GetMapping("/me")
    public UserResponse me(Authentication authentication) {
        return UserResponse.from(userService.findByUsername(authentication.getName()));
    }
}
