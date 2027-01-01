package com.logitrack.identityfleet.controller;

import com.logitrack.identityfleet.dto.MyProfileResponse;
import com.logitrack.identityfleet.dto.MyProfileUpdateRequest;
import com.logitrack.identityfleet.service.MyProfileService;
import jakarta.validation.Valid;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/utilisateurs/me")
public class MyProfileController {
    private final MyProfileService profiles;

    public MyProfileController(MyProfileService profiles) {
        this.profiles = profiles;
    }

    @GetMapping
    public MyProfileResponse get(@AuthenticationPrincipal Jwt jwt) {
        return profiles.get(jwt);
    }

    @PutMapping
    public MyProfileResponse update(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody MyProfileUpdateRequest request) {
        return profiles.update(jwt, request);
    }
}
