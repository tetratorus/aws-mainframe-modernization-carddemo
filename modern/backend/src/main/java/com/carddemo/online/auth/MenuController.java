package com.carddemo.online.auth;

import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/menus")
public class MenuController {

    private final MenuService menuService;
    private final RoleGuard roleGuard;

    public MenuController(MenuService menuService, RoleGuard roleGuard) {
        this.menuService = menuService;
        this.roleGuard = roleGuard;
    }

    @GetMapping
    public MenuResponse getMenus(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestParam(value = "type", required = false) String type
    ) {
        AuthSession session = roleGuard.requireAuthenticated(authorization);
        return menuService.getMenuForSession(session, type);
    }

    @GetMapping("/main")
    public MenuResponse getMainMenu(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization
    ) {
        AuthSession session = roleGuard.requireAuthenticated(authorization);
        return menuService.getMainMenu(session);
    }

    @GetMapping("/admin")
    public MenuResponse getAdminMenu(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization
    ) {
        AuthSession session = roleGuard.requireAdmin(authorization);
        return menuService.getAdminMenu(session);
    }

    @PostMapping("/select")
    public MenuSelectResponse selectOption(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestBody(required = false) MenuSelectRequest request
    ) {
        AuthSession session = roleGuard.requireAuthenticated(authorization);
        return menuService.selectOption(session, request);
    }
}
