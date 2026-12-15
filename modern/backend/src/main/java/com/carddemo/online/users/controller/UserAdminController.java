package com.carddemo.online.users.controller;

import com.carddemo.online.users.dto.UserActionResponse;
import com.carddemo.online.users.dto.UserCreateRequest;
import com.carddemo.online.users.dto.UserDetailDto;
import com.carddemo.online.users.dto.UserListResponse;
import com.carddemo.online.users.dto.UserSelectionRequest;
import com.carddemo.online.users.dto.UserSelectionResponse;
import com.carddemo.online.users.dto.UserUpdateRequest;
import com.carddemo.online.users.service.UserAdminAuthService;
import com.carddemo.online.users.service.UserAdminService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for CardDemo Admin User Management (COUSR00C, COUSR01C, COUSR02C, COUSR03C).
 */
@RestController
@RequestMapping("/api/users")
public class UserAdminController {

    private final UserAdminService userAdminService;
    private final UserAdminAuthService authService;

    public UserAdminController(UserAdminService userAdminService, UserAdminAuthService authService) {
        this.userAdminService = userAdminService;
        this.authService = authService;
    }

    @GetMapping
    public UserListResponse listUsers(
            @RequestHeader(value = "X-User-Id", required = false) String callerUserId,
            @RequestHeader(value = "X-User-Type", required = false) String callerUserType,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(value = "search", required = false) String search,
            @RequestParam(value = "direction", required = false) String direction,
            @RequestParam(value = "cursor", required = false) String cursor,
            @RequestParam(value = "pageNum", required = false) Integer pageNum,
            @RequestParam(value = "hasNextPage", required = false) Boolean hasNextPage) {
        authService.requireAdmin(callerUserId, callerUserType, authorization);
        return userAdminService.listUsers(search, direction, cursor, pageNum, hasNextPage);
    }

    @PostMapping("/select")
    public UserSelectionResponse selectUser(
            @RequestHeader(value = "X-User-Id", required = false) String callerUserId,
            @RequestHeader(value = "X-User-Type", required = false) String callerUserType,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody UserSelectionRequest request) {
        authService.requireAdmin(callerUserId, callerUserType, authorization);
        return userAdminService.validateSelection(request);
    }

    @GetMapping("/{userId}")
    public UserDetailDto getUser(
            @RequestHeader(value = "X-User-Id", required = false) String callerUserId,
            @RequestHeader(value = "X-User-Type", required = false) String callerUserType,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable("userId") String userId,
            @RequestParam(value = "mode", required = false, defaultValue = "update") String mode) {
        authService.requireAdmin(callerUserId, callerUserType, authorization);
        return userAdminService.getUser(userId, mode);
    }

    @PostMapping
    public ResponseEntity<UserActionResponse> createUser(
            @RequestHeader(value = "X-User-Id", required = false) String callerUserId,
            @RequestHeader(value = "X-User-Type", required = false) String callerUserType,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody UserCreateRequest request) {
        authService.requireAdmin(callerUserId, callerUserType, authorization);
        UserActionResponse response = userAdminService.createUser(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PutMapping("/{userId}")
    public UserActionResponse updateUser(
            @RequestHeader(value = "X-User-Id", required = false) String callerUserId,
            @RequestHeader(value = "X-User-Type", required = false) String callerUserType,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable("userId") String userId,
            @RequestBody UserUpdateRequest request) {
        authService.requireAdmin(callerUserId, callerUserType, authorization);
        return userAdminService.updateUser(userId, request);
    }

    @DeleteMapping("/{userId}")
    public UserActionResponse deleteUser(
            @RequestHeader(value = "X-User-Id", required = false) String callerUserId,
            @RequestHeader(value = "X-User-Type", required = false) String callerUserType,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable("userId") String userId) {
        authService.requireAdmin(callerUserId, callerUserType, authorization);
        return userAdminService.deleteUser(userId);
    }
}
