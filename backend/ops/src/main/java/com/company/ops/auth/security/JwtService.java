package com.company.ops.auth.security;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Service
public class JwtService {
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();

    private final ObjectMapper objectMapper;
    private final byte[] secret;
    private final long expirationSeconds;

    public JwtService(
            ObjectMapper objectMapper,
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.expiration-seconds:7200}") long expirationSeconds) {
        if (secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException("app.jwt.secret 至少需要 32 字节");
        }
        this.objectMapper = objectMapper;
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.expirationSeconds = expirationSeconds;
    }

    public String generate(UserPrincipal principal) {
        Instant now = Instant.now();
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("sub", principal.getUsername());
        claims.put("uid", principal.getId());
        claims.put("iat", now.getEpochSecond());
        claims.put("exp", now.plusSeconds(expirationSeconds).getEpochSecond());
        return encode(Map.of("alg", "HS256", "typ", "JWT")) + "." + encode(claims);
    }

    public String sign(String unsignedToken) {
        return unsignedToken + "." + ENCODER.encodeToString(hmac(unsignedToken));
    }

    public String extractUsername(String token) {
        Map<String, Object> claims = parseAndVerify(token);
        return (String) claims.get("sub");
    }

    public boolean isValid(String token, UserDetails userDetails) {
        Map<String, Object> claims = parseAndVerify(token);
        Object expiration = claims.get("exp");
        return userDetails.getUsername().equals(claims.get("sub"))
                && expiration instanceof Number
                && ((Number) expiration).longValue() > Instant.now().getEpochSecond()
                && userDetails.isEnabled();
    }

    public long getExpirationSeconds() {
        return expirationSeconds;
    }

    private Map<String, Object> parseAndVerify(String token) {
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            throw new IllegalArgumentException("无效令牌");
        }
        String unsignedToken = parts[0] + "." + parts[1];
        if (!java.security.MessageDigest.isEqual(hmac(unsignedToken), DECODER.decode(parts[2]))) {
            throw new IllegalArgumentException("无效签名");
        }
        try {
            return objectMapper.readValue(DECODER.decode(parts[1]), new TypeReference<>() {});
        } catch (Exception exception) {
            throw new IllegalArgumentException("无效令牌", exception);
        }
    }

    private String encode(Object value) {
        try {
            return ENCODER.encodeToString(objectMapper.writeValueAsBytes(value));
        } catch (JacksonException exception) {
            throw new IllegalStateException("令牌生成失败", exception);
        }
    }

    private byte[] hmac(String value) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret, HMAC_ALGORITHM));
            return mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
        } catch (Exception exception) {
            throw new IllegalStateException("令牌签名失败", exception);
        }
    }
}
