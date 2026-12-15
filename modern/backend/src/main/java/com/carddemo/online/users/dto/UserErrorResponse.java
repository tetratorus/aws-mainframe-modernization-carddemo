package com.carddemo.online.users.dto;

public record UserErrorResponse(
        String message,
        String field
) {}
