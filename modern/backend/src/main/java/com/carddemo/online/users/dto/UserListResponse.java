package com.carddemo.online.users.dto;

import java.util.List;

/**
 * Mirrors COUSR00C COMMAREA pagination state (CDEMO-CU00-INFO) and 10-row screen table.
 */
public record UserListResponse(
        List<UserSummaryDto> users,
        int pageNum,
        boolean hasNextPage,
        String firstUserId,
        String lastUserId,
        String message
) {}
