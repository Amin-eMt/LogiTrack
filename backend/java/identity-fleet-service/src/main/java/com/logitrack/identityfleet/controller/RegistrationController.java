package com.logitrack.identityfleet.controller;

import com.logitrack.identityfleet.dto.RegistrationRequest;
import com.logitrack.identityfleet.service.RegistrationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validator;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;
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

    private final ObjectMapper mapper;
    private final Validator validator;
    public RegistrationController(RegistrationService registrations, ObjectMapper mapper, Validator validator) {
        this.registrations = registrations;
        this.mapper = mapper;
        this.validator = validator;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<RegistrationService.Result> register(@RequestBody JsonNode json, HttpServletRequest servlet) {
        return submit(parse(json), null, servlet);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<RegistrationService.Result> registerMultipart(
            @RequestPart("registration") JsonNode json, @RequestPart(value = "document", required = false) MultipartFile document,
            HttpServletRequest servlet) {
        return submit(parse(json), document, servlet);
    }

    private RegistrationRequest parse(JsonNode json) {
        try {
            var request = mapper.readerFor(RegistrationRequest.class)
                .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).readValue(json);
            var typed = (RegistrationRequest) request;
            if (!validator.validate(typed).isEmpty()) throw new IllegalArgumentException();
            return typed;
        } catch (java.io.IOException ex) { throw new IllegalArgumentException("Requête invalide"); }
    }
    private ResponseEntity<RegistrationService.Result> submit(RegistrationRequest request, MultipartFile document,
            HttpServletRequest servlet) {
        if (!allow(servlet.getRemoteAddr())) return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        var result = registrations.register(request, document);
        return ResponseEntity.status(result.status().equals("PENDING") ? HttpStatus.ACCEPTED : HttpStatus.CREATED)
            .body(result);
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
