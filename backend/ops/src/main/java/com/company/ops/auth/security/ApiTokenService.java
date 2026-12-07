package com.company.ops.auth.security;

import com.company.ops.audit.service.AuditService;
import com.company.ops.common.exception.ApiException;
import com.company.ops.user.entity.User;
import com.company.ops.user.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ApiTokenService {
    private final ApiTokenRepository tokens;
    private final UserRepository users;
    private final AuditService audit;
    private final SecureRandom secureRandom = new SecureRandom();

    public ApiTokenService(ApiTokenRepository tokens, UserRepository users, AuditService audit) {
        this.tokens = tokens;
        this.users = users;
        this.audit = audit;
    }

    @Transactional
    public CreatedApiTokenResponse create(CreateApiTokenRequest request, String username, String sourceIp) {
        User user = requireUser(username);
        Set<String> available = new LinkedHashSet<>();
        for (GrantedAuthority authority : UserPrincipal.from(user).getAuthorities()) {
            if (!authority.getAuthority().startsWith("ROLE_")
                    && !authority.getAuthority().equals("INTERACTIVE_LOGIN")) {
                available.add(authority.getAuthority());
            }
        }
        Set<String> requested = new LinkedHashSet<>(request.permissions());
        if (!available.containsAll(requested)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "令牌权限不能超出当前用户权限");
        }

        byte[] secret = new byte[32];
        secureRandom.nextBytes(secret);
        String plainToken = "aop_" + Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
        ApiToken token = tokens.save(new ApiToken(user.getId(), request.name().trim(), sha256(plainToken),
                plainToken.substring(0, 12), requested, request.expiresAt()));
        audit.record(username, sourceIp, "API_TOKEN_CREATE", "API_TOKEN", token.getId().toString(),
                "SUCCESS", "name=" + token.getName() + ", permissions=" + requested.size());
        return new CreatedApiTokenResponse(ApiTokenResponse.from(token), plainToken);
    }

    @Transactional(readOnly = true)
    public List<ApiTokenResponse> list(String username) {
        User user = requireUser(username);
        return tokens.findByUserIdOrderByCreatedAtDesc(user.getId()).stream()
                .map(ApiTokenResponse::from).toList();
    }

    @Transactional
    public ApiTokenResponse revoke(Long id, String username, String sourceIp) {
        User user = requireUser(username);
        ApiToken token = tokens.findById(id)
                .filter(item -> item.getUserId().equals(user.getId()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "API 令牌不存在"));
        if (token.getRevokedAt() == null) token.revoke(Instant.now());
        audit.record(username, sourceIp, "API_TOKEN_REVOKE", "API_TOKEN", id.toString(),
                "SUCCESS", "name=" + token.getName());
        return ApiTokenResponse.from(token);
    }

    @Transactional
    public UserPrincipal authenticate(String plainToken) {
        ApiToken token = tokens.findByTokenHash(sha256(plainToken))
                .orElseThrow(() -> new BadCredentialsException("API token invalid"));
        Instant now = Instant.now();
        if (!token.isActive(now)) throw new BadCredentialsException("API token expired or revoked");
        User user = users.findById(token.getUserId())
                .orElseThrow(() -> new BadCredentialsException("API token owner missing"));
        UserPrincipal principal = UserPrincipal.fromApiToken(user, token.permissionSet());
        if (!principal.isEnabled()) throw new BadCredentialsException("API token owner disabled");
        token.markUsed(now);
        return principal;
    }

    private User requireUser(String username) {
        return users.findByUsername(username)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "用户不存在"));
    }

    private String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 unavailable", exception);
        }
    }
}
