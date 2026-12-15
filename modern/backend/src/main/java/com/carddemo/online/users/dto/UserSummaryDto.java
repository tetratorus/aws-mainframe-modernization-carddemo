package com.carddemo.online.users.dto;

public record UserSummaryDto(
        String userId,
        String firstName,
        String lastName,
        String userType
) {}
