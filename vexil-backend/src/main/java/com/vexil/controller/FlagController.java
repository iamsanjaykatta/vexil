package com.vexil.controller;

import com.vexil.dto.FlagRequest;
import com.vexil.dto.FlagToggleRequest;
import com.vexil.model.Flag;
import com.vexil.service.FlagService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/flags")
@RequiredArgsConstructor
public class FlagController {

    private final FlagService flagService;

    @GetMapping
    public ResponseEntity<List<Flag>> getAllFlags() {
        return ResponseEntity.ok(flagService.getAllFlags());
    }

    @GetMapping("/{key}/details")
    public ResponseEntity<Flag> getFlagDetails(@PathVariable String key) {
        return ResponseEntity.ok(flagService.getFlagByKey(key));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Flag> createFlag(@Valid @RequestBody FlagRequest request, Principal principal) {
        String username = principal != null ? principal.getName() : "system";
        Flag created = flagService.createFlag(request, username);
        return new ResponseEntity<>(created, HttpStatus.CREATED);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Flag> updateFlag(
            @PathVariable UUID id,
            @Valid @RequestBody FlagRequest request,
            Principal principal
    ) {
        String username = principal != null ? principal.getName() : "system";
        Flag updated = flagService.updateFlag(id, request, username);
        return ResponseEntity.ok(updated);
    }

    @PatchMapping("/{id}/toggle")
    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATOR')")
    public ResponseEntity<Flag> toggleFlag(
            @PathVariable UUID id,
            @RequestBody FlagToggleRequest request,
            Principal principal
    ) {
        String username = principal != null ? principal.getName() : "system";
        Flag toggled = flagService.toggleFlag(id, request.isEnabled(), username);
        return ResponseEntity.ok(toggled);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteFlag(@PathVariable UUID id, Principal principal) {
        String username = principal != null ? principal.getName() : "system";
        flagService.deleteFlag(id, username);
        return ResponseEntity.noContent().build();
    }
}
