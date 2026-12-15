package com.carddemo.online.users.dto;

public record UserActionResponse(
        String userId,
        String message,
        UserSummaryDto user
) {}
