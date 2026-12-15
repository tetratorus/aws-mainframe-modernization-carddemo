package com.carddemo.online.users.dto;

public record UserDetailDto(
        String userId,
        String firstName,
        String lastName,
        String password,
        String userType,
        String message
) {}
