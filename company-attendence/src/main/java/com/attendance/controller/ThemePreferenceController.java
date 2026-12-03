package com.attendance.controller;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/theme")
public class ThemePreferenceController {

    private static final Set<String> VALID_THEMES = Set.of("minimalist", "cyberpunk", "glassmorphism");

    @PostMapping
    public ResponseEntity<Map<String, String>> saveTheme(
            @RequestBody Map<String, String> payload,
            HttpServletResponse response) {

        String theme = payload == null ? "minimalist" : payload.getOrDefault("theme", "minimalist");
        if (!VALID_THEMES.contains(theme)) {
            return ResponseEntity.badRequest().body(Map.of("message", "Invalid theme name."));
        }

        Cookie cookie = new Cookie("ui-theme", theme);
        cookie.setPath("/");
        cookie.setMaxAge(60 * 60 * 24 * 365);
        cookie.setHttpOnly(false);
        response.addCookie(cookie);

        return ResponseEntity.ok(Map.of("theme", theme, "status", "saved"));
    }
}
