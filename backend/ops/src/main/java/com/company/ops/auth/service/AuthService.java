package com.company.ops.auth.service;

import com.company.ops.auth.dto.AuthResponse;
import com.company.ops.auth.dto.LoginRequest;
import com.company.ops.auth.dto.RegisterRequest;
import com.company.ops.auth.security.JwtService;
import com.company.ops.auth.security.UserPrincipal;
import com.company.ops.user.dto.UserResponse;
import com.company.ops.user.entity.User;
import com.company.ops.user.service.UserService;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
    private final AuthenticationManager authenticationManager;
    private final UserService userService;
    private final JwtService jwtService;

    public AuthService(AuthenticationManager authenticationManager, UserService userService, JwtService jwtService) {
        this.authenticationManager = authenticationManager;
        this.userService = userService;
        this.jwtService = jwtService;
    }

    public AuthResponse register(RegisterRequest request) {
        User user = userService.create(request.username(), request.email(), request.password());
        return response(UserPrincipal.from(user), user);
    }

    public AuthResponse login(LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.username(), request.password()));
        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        return response(principal, userService.findByUsername(principal.getUsername()));
    }

    private AuthResponse response(UserPrincipal principal, User user) {
        String unsignedToken = jwtService.generate(principal);
        String token = jwtService.sign(unsignedToken);
        return new AuthResponse(token, "Bearer", jwtService.getExpirationSeconds(), UserResponse.from(user));
    }
}
