package ru.itmo.is2.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class SpaController {
    @GetMapping({"/", "/login", "/register", "/routes", "/routes/{id}", "/locations", "/coordinates", "/special", "/import", "/users"})
    public String index() {
        return "forward:/index.html";
    }
}
