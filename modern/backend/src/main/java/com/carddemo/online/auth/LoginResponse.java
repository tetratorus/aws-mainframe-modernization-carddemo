package com.carddemo.online.auth;

public record LoginResponse(
        String token,
        UserSummary user,
        String targetProgram,
        String targetTranId,
        String targetRoute,
        Commarea commarea,
        ScreenHeader header
) {
}
