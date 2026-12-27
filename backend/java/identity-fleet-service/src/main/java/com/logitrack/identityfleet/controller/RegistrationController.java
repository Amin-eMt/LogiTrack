package com.logitrack.identityfleet.controller;

import com.logitrack.identityfleet.dto.RegistrationRequest;
import com.logitrack.identityfleet.service.RegistrationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.LinkedHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/registrations")
public class RegistrationController {
    private final RegistrationService registrations;
    private final LinkedHashMap<String, Window> limits = new LinkedHashMap<>();
    private record Window(long start, int count) { }

    public RegistrationController(RegistrationService registrations) {
        this.registrations = registrations;
    }

    @PostMapping
    public ResponseEntity<Void> register(@Valid @RequestBody RegistrationRequest request, HttpServletRequest servlet) {
        if (!allow(servlet.getRemoteAddr())) return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        registrations.register(request);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    // Local protection. Deploy a shared rate limiter at the gateway for multiple instances.
    private synchronized boolean allow(String address) {
        long now = System.currentTimeMillis();
        limits.entrySet().removeIf(entry -> now - entry.getValue().start() >= 60_000);
        Window window = limits.get(address);
        if (window == null) {
            if (limits.size() >= 4096) return false;
            limits.put(address, new Window(now, 1));
            return true;
        }
        if (window.count() >= 15) return false;
        limits.put(address, new Window(window.start(), window.count() + 1));
        return true;
    }
}
