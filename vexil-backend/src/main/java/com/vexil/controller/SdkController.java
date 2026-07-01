package com.vexil.controller;

import com.vexil.dto.EvaluationRequest;
import com.vexil.dto.EvaluationResponse;
import com.vexil.service.FlagService;
import com.vexil.service.SseService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/v1/sdk")
@RequiredArgsConstructor
public class SdkController {

    private final FlagService flagService;
    private final SseService sseService;

    /**
     * Evaluates a feature flag via POST with JSON context body.
     */
    @PostMapping("/eval")
    public ResponseEntity<EvaluationResponse> evaluatePost(@Valid @RequestBody EvaluationRequest request) {
        log.debug("SDK eval request POST: flagKey={}", request.getFlagKey());
        EvaluationResponse response = flagService.evaluateFlag(request.getFlagKey(), request.getContext());
        return ResponseEntity.ok(response);
    }

    /**
     * Evaluates a feature flag via GET with URL query parameters.
     * E.g. GET /api/v1/sdk/eval?flagKey=new-checkout&userId=user_1&country=US
     */
    @GetMapping("/eval")
    public ResponseEntity<EvaluationResponse> evaluateGet(
            @RequestParam String flagKey,
            @RequestParam Map<String, String> allParams
    ) {
        log.debug("SDK eval request GET: flagKey={}", flagKey);
        
        // Extract context by copying all parameters except flagKey
        Map<String, String> context = new HashMap<>(allParams);
        context.remove("flagKey");

        EvaluationResponse response = flagService.evaluateFlag(flagKey, context);
        return ResponseEntity.ok(response);
    }

    /**
     * SDK Client registers for persistent real-time updates.
     */
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamUpdates() {
        log.info("SDK client registering for server-sent events stream");
        return sseService.createConnection();
    }

    /**
     * Returns statistics of connected client SDKs.
     */
    @GetMapping("/connections/count")
    public ResponseEntity<Map<String, Integer>> getActiveConnections() {
        int count = sseService.getActiveConnectionCount();
        return ResponseEntity.ok(Map.of("connections", count));
    }
}
