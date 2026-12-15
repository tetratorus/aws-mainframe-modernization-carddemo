package com.carddemo.online.auth;

public record LoginRequest(
        String userId,
        String password
) {
}
