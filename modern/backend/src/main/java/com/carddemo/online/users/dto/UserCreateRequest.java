package com.carddemo.online.users.dto;

public record UserCreateRequest(
        String userId,
        String firstName,
        String lastName,
        String password,
        String userType
) {}
