package com.carddemo.online.users.service;

import com.carddemo.online.auth.AuthSession;
import com.carddemo.online.auth.AuthSessionStore;
import com.carddemo.online.users.exception.UserAdminException;
import com.carddemo.shared.entity.User;
import com.carddemo.shared.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Enforces CICS Admin Menu (COADM01C / CDEMO-USRTYP-ADMIN = 'A') access control
 * for COUSR00C-COUSR03C user management endpoints.
 */
@Service
public class UserAdminAuthService {

    public static final String MSG_AUTH_REQUIRED = "Admin authentication required...";
    public static final String MSG_ADMIN_REQUIRED = "Access denied. Admin privileges required...";

    private final UserRepository userRepository;
    private final AuthSessionStore authSessionStore;

    public UserAdminAuthService(UserRepository userRepository, AuthSessionStore authSessionStore) {
        this.userRepository = userRepository;
        this.authSessionStore = authSessionStore;
    }

    public void requireAdmin(String userIdHeader, String userTypeHeader, String authorizationHeader) {
        boolean hasUserId = isPresent(userIdHeader);
        boolean hasUserType = isPresent(userTypeHeader);
        boolean hasAuth = isPresent(authorizationHeader);

        if (!hasUserId && !hasUserType && !hasAuth) {
            throw new UserAdminException(HttpStatus.UNAUTHORIZED, MSG_AUTH_REQUIRED);
        }

        if (hasUserId) {
            String trimmedId = userIdHeader.trim();
            Optional<User> userOpt = userRepository.findByUserIdIgnoreCase(trimmedId);
            if (userOpt.isEmpty() || !"A".equalsIgnoreCase(userOpt.get().getUserType())) {
                throw new UserAdminException(HttpStatus.FORBIDDEN, MSG_ADMIN_REQUIRED);
            }
            return;
        }

        if (hasUserType) {
            if (!"A".equalsIgnoreCase(userTypeHeader.trim())) {
                throw new UserAdminException(HttpStatus.FORBIDDEN, MSG_ADMIN_REQUIRED);
            }
            return;
        }

        // Fall back to Authorization: Bearer <token>
        String token = authorizationHeader.trim();
        if (token.regionMatches(true, 0, "Bearer ", 0, 7)) {
            token = token.substring(7).trim();
        }
        if (token.isEmpty()) {
            throw new UserAdminException(HttpStatus.UNAUTHORIZED, MSG_AUTH_REQUIRED);
        }

        if (isAdminToken(token)) {
            return;
        }
        throw new UserAdminException(HttpStatus.FORBIDDEN, MSG_ADMIN_REQUIRED);
    }

    private boolean isAdminToken(String token) {
        // 0. Active bearer session issued by /api/auth/login (COSGN00C)
        Optional<AuthSession> session = authSessionStore.findSession(token);
        if (session.isPresent()) {
            return "A".equalsIgnoreCase(session.get().user().userType());
        }

        // 1. Direct userId lookup (e.g. simple session token = userId)
        Optional<User> directUser = userRepository.findByUserIdIgnoreCase(token);
        if (directUser.isPresent()) {
            return "A".equalsIgnoreCase(directUser.get().getUserType());
        }

        // 2. Colon-delimited token (e.g. "ADMIN001:A" or "A:ADMIN001")
        if (token.contains(":")) {
            String[] parts = token.split(":");
            if (parts.length >= 2) {
                Optional<User> byFirst = userRepository.findByUserIdIgnoreCase(parts[0].trim());
                if (byFirst.isPresent()) {
                    return "A".equalsIgnoreCase(byFirst.get().getUserType());
                }
            }
        }

        // 3. JWT payload (header.payload.sig) or Base64 JSON with userType/sub
        String payloadCandidate = token;
        String[] jwtParts = token.split("\\.");
        if (jwtParts.length == 3) {
            payloadCandidate = jwtParts[1];
        }
        try {
            byte[] decoded = Base64.getUrlDecoder().decode(payloadCandidate);
            String text = new String(decoded, StandardCharsets.UTF_8);
            if (text.contains("\"userType\":\"A\"") || text.contains("\"userType\": \"A\"")) {
                return true;
            }
        } catch (IllegalArgumentException ignored) {
            // Not base64
        }

        return false;
    }

    private static boolean isPresent(String value) {
        return value != null && !value.trim().isEmpty();
    }
}
