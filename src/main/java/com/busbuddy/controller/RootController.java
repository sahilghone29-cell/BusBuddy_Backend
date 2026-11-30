package com.busbuddy.controller;

import com.busbuddy.dto.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class RootController {

    /**
     * Root service info endpoint so base-URL visits return HTTP 200 instead of 403/404.
     */
    @GetMapping("/")
    public ResponseEntity<ApiResponse<Map<String, String>>> index() {
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
                "status", "UP",
                "service", "busbuddy-backend",
                "health", "/actuator/health",
                "docs", "/swagger-ui.html"
        )));
    }
}
