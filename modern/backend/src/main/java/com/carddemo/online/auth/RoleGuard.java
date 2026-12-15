package com.carddemo.online.auth;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Extracts bearer tokens and enforces session authentication and Admin ('A') vs Regular ('U') role checks.
 */
@Component
public class RoleGuard {

    public static final String MSG_NO_ACCESS_ADMIN_ONLY = "No access - Admin Only option...";
    public static final String MSG_UNAUTHORIZED = "Authentication required. Please sign on.";

    private final AuthSessionStore sessionStore;

    public RoleGuard(AuthSessionStore sessionStore) {
        this.sessionStore = sessionStore;
    }

    public String extractBearerToken(String authorizationHeader) {
        if (authorizationHeader == null || authorizationHeader.isBlank()) {
            return null;
        }
        String trimmed = authorizationHeader.trim();
        if (trimmed.regionMatches(true, 0, "Bearer ", 0, 7)) {
            String token = trimmed.substring(7).trim();
            return token.isEmpty() ? null : token;
        }
        return null;
    }

    public AuthSession requireAuthenticated(String authorizationHeader) {
        String token = extractBearerToken(authorizationHeader);
        return sessionStore.findSession(token)
                .orElseThrow(() -> new AuthException(HttpStatus.UNAUTHORIZED, MSG_UNAUTHORIZED));
    }

    public AuthSession requireAdmin(String authorizationHeader) {
        AuthSession session = requireAuthenticated(authorizationHeader);
        requireAdmin(session);
        return session;
    }

    public void requireAdmin(AuthSession session) {
        if (!Commarea.USER_TYPE_ADMIN.equalsIgnoreCase(session.user().userType())) {
            throw new AuthException(HttpStatus.FORBIDDEN, MSG_NO_ACCESS_ADMIN_ONLY);
        }
    }
}
