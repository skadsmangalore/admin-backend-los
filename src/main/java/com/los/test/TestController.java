package com.los.test;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/test")
public class TestController {
    @GetMapping("/whoami")
    public String whoAmI() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return "Authenticated as: " + auth.getName() + " | Authorities: " + auth.getAuthorities();
    }
}