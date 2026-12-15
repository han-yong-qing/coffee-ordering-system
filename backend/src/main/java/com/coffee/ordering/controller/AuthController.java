package com.coffee.ordering.controller;

import com.coffee.ordering.common.ApiResponse;
import com.coffee.ordering.service.AuthService;
import com.coffee.ordering.service.LoginRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class AuthController {
    public record AdminLogin(@NotBlank @Size(max=64) String username, @NotBlank @Size(max=72) String password) { }
    public record WxLogin(@NotBlank @Size(max=256) String code) { }
    private final AuthService auth;
    private final LoginRateLimiter limits;
    public AuthController(AuthService auth, LoginRateLimiter limits) { this.auth=auth; this.limits=limits; }
    @PostMapping("/admin/auth/login")
    public ApiResponse<AuthService.LoginView> admin(@Valid @RequestBody AdminLogin body, HttpServletRequest req) {
        limits.check(req.getRemoteAddr()); return ApiResponse.success(auth.adminLogin(body.username().trim(),body.password()));
    }
    @PostMapping("/auth/wx-login")
    public ApiResponse<AuthService.LoginView> wx(@Valid @RequestBody WxLogin body, HttpServletRequest req) {
        limits.check(req.getRemoteAddr()); return ApiResponse.success(auth.wxLogin(body.code()));
    }
    @PostMapping("/auth/dev-login")
    public ApiResponse<AuthService.LoginView> dev(HttpServletRequest req) {
        limits.check(req.getRemoteAddr()); return ApiResponse.success(auth.devLogin());
    }
    @GetMapping("/auth/options") public ApiResponse<Map<String,Boolean>> options() { return ApiResponse.success(auth.options()); }
    @GetMapping("/auth/me") public ApiResponse<AuthService.UserView> me(Authentication principal) {
        return ApiResponse.success(auth.me(Long.parseLong(principal.getName())));
    }
}
