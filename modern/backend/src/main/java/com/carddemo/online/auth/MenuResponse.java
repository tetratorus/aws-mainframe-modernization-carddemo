package com.carddemo.online.auth;

import java.util.List;

public record MenuResponse(
        String menuType,
        String title,
        String tranId,
        String programName,
        ScreenHeader header,
        UserSummary user,
        Commarea commarea,
        List<MenuOption> options
) {
}
