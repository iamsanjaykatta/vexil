package com.vexil.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

@Slf4j
@Service
public class SseService {

    // Thread-safe list of active SSE connections
    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();

    /**
     * Registers a new SSE client emitter stream.
     */
    public SseEmitter createConnection() {
        // 30 minutes timeout
        SseEmitter emitter = new SseEmitter(1800000L);

        emitter.onCompletion(() -> {
            log.debug("SSE emitter completed. Removing from active registry.");
            emitters.remove(emitter);
        });

        emitter.onTimeout(() -> {
            log.debug("SSE emitter timed out. Removing from active registry.");
            emitters.remove(emitter);
        });

        emitter.onError((e) -> {
            log.debug("SSE emitter encountered an error. Removing from active registry. Error: {}", e.getMessage());
            emitters.remove(emitter);
        });

        emitters.add(emitter);
        log.info("New SSE client connection established. Active clients: {}", emitters.size());

        // Send a handshake message to initialize connection
        try {
            emitter.send(SseEmitter.event()
                    .name("connected")
                    .data("Vexil streaming session initialized"));
        } catch (IOException e) {
            emitters.remove(emitter);
        }

        return emitter;
    }

    /**
     * Broadcasts an update payload to all active clients.
     */
    public void broadcast(String eventType, Object data) {
        if (emitters.isEmpty()) {
            return;
        }

        log.info("Broadcasting event [{}] to {} active SSE clients", eventType, emitters.size());
        List<SseEmitter> deadEmitters = new ArrayList<>();

        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event()
                        .name(eventType)
                        .data(data));
            } catch (Exception e) {
                deadEmitters.add(emitter);
            }
        }

        if (!deadEmitters.isEmpty()) {
            emitters.removeAll(deadEmitters);
            log.info("Pruned {} inactive SSE client streams. Remaining active: {}", deadEmitters.size(), emitters.size());
        }
    }

    /**
     * Returns the count of currently connected SDK clients.
     */
    public int getActiveConnectionCount() {
        return emitters.size();
    }
}
