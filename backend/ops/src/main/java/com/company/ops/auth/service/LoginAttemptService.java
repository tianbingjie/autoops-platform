package com.company.ops.auth.service;

import com.company.ops.common.exception.ApiException;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class LoginAttemptService {
    private static final int MAX_ATTEMPTS = 5;
    private static final long WINDOW_SECONDS = 900;
    private final ConcurrentHashMap<String, Attempt> attempts = new ConcurrentHashMap<>();

    public void check(String key) {
        Attempt attempt = attempts.get(key);
        if (attempt != null && attempt.expiresAt().isAfter(Instant.now()) && attempt.count() >= MAX_ATTEMPTS) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "登录失败次数过多，请稍后重试");
        }
    }

    public void failed(String key) {
        attempts.compute(key, (ignored, current) -> current == null || current.expiresAt().isBefore(Instant.now())
                ? new Attempt(1, Instant.now().plusSeconds(WINDOW_SECONDS))
                : new Attempt(current.count() + 1, current.expiresAt()));
    }

    public void succeeded(String key) { attempts.remove(key); }
    private record Attempt(int count, Instant expiresAt) {}
}
