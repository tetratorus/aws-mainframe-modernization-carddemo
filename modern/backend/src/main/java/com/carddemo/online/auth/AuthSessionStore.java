package com.carddemo.online.auth;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
public class AuthSessionStore {

    private final SecureRandom secureRandom = new SecureRandom();
    private final ConcurrentHashMap<String, AuthSession> sessions = new ConcurrentHashMap<>();

    public AuthSession createSession(UserSummary user, Commarea commarea) {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        AuthSession session = new AuthSession(token, user, commarea, Instant.now());
        sessions.put(token, session);
        return session;
    }

    public Optional<AuthSession> findSession(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(sessions.get(token));
    }

    public Optional<AuthSession> updateCommarea(String token, Commarea commarea) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(sessions.computeIfPresent(token, (k, existing) -> existing.withCommarea(commarea)));
    }

    public void removeSession(String token) {
        if (token != null && !token.isBlank()) {
            sessions.remove(token);
        }
    }

    public void clearAll() {
        sessions.clear();
    }
}
