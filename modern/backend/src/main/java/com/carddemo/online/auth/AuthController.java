package com.carddemo.online.auth;

import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final RoleGuard roleGuard;

    public AuthController(AuthService authService, RoleGuard roleGuard) {
        this.authService = authService;
        this.roleGuard = roleGuard;
    }

    @PostMapping("/login")
    public LoginResponse login(@RequestBody(required = false) LoginRequest request) {
        return authService.login(request);
    }

    @GetMapping("/me")
    public Map<String, Object> me(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization
    ) {
        AuthSession session = roleGuard.requireAuthenticated(authorization);
        return Map.of(
                "user", session.user(),
                "commarea", session.commarea()
        );
    }

    @PostMapping("/logout")
    public Map<String, String> logout(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization
    ) {
        String token = roleGuard.extractBearerToken(authorization);
        String message = authService.logout(token);
        return Map.of("message", message);
    }
}
