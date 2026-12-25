package com.example.vinguyen.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Forwards clean frontend SPA routes (including /admin/dashboard for TC14) to index.html.
 */
@Controller
public class SpaForwardController {

    @GetMapping({
            "/login",
            "/register",
            "/post",
            "/my-listings",
            "/profile",
            "/products/{id:[0-9]+}",
            "/admin",
            "/admin/dashboard",
            "/admin/{subpath}"
    })
    public String forwardSpa() {
        return "forward:/index.html";
    }
}
