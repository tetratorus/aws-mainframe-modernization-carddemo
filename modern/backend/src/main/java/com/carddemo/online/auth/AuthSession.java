package com.carddemo.online.auth;

import java.time.Instant;

public record AuthSession(
        String token,
        UserSummary user,
        Commarea commarea,
        Instant createdAt
) {
    public AuthSession withCommarea(Commarea updatedCommarea) {
        return new AuthSession(token, user, updatedCommarea, createdAt);
    }
}
