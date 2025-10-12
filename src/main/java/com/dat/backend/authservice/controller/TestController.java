package com.dat.backend.authservice.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TestController {

    @GetMapping("/test")
    public String test(Authentication authentication) {
        return "Hello, " + authentication.getName() + "!";
    }

    @GetMapping("/user")
    @PreAuthorize("hasRole('user')")
    public String userEndpoint(Authentication authentication) {
        System.out.println(authentication.getAuthorities());
        return "User endpoint accessed by " + authentication.getName();
    }

    @GetMapping("/admin")
    @PreAuthorize("hasRole('admin')")
    public String adminEndpoint(Authentication authentication) {
        return "Admin endpoint accessed by " + authentication.getName();
    }
}
