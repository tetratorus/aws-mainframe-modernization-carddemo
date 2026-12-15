package com.carddemo.online.users.dto;

public record UserSelectionResponse(
        String action,
        String targetProgram,
        String targetRoute,
        String userId
) {}
