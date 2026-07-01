package com.vexil.service;

import com.vexil.dto.EvaluationResponse;
import com.vexil.dto.FlagRequest;
import com.vexil.model.Flag;
import com.vexil.model.TargetRule;
import com.vexil.repository.FlagRepository;
import com.vexil.rules.RuleEvaluator;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class FlagService {

    private final FlagRepository flagRepository;
    private final RuleEvaluator ruleEvaluator;
    private final AuditLogService auditLogService;
    private final SseService sseService;
    private final CacheManager cacheManager;

    public List<Flag> getAllFlags() {
        return flagRepository.findAll();
    }

    /**
     * Fetches a flag by its key. Cached to avoid hit to the database on evaluation loops.
     */
    @Cacheable(value = "flags", key = "#key")
    public Flag getFlagByKey(String key) {
        log.info("Database hit: Fetching flag by key [{}]", key);
        return flagRepository.findByKeyWithRules(key)
                .orElseThrow(() -> new EntityNotFoundException("Flag not found with key: " + key));
    }

    @Transactional
    public Flag createFlag(FlagRequest request, String username) {
        if (flagRepository.existsByKey(request.getKey())) {
            throw new IllegalArgumentException("Flag key '" + request.getKey() + "' already exists");
        }

        Flag flag = Flag.builder()
                .key(request.getKey())
                .name(request.getName())
                .description(request.getDescription())
                .enabled(request.isEnabled())
                .defaultOnValue(request.getDefaultOnValue())
                .defaultOffValue(request.getDefaultOffValue())
                .rules(new ArrayList<>())
                .build();

        if (request.getRules() != null) {
            for (var ruleReq : request.getRules()) {
                TargetRule rule = TargetRule.builder()
                        .flag(flag)
                        .attribute(ruleReq.getAttribute())
                        .operator(ruleReq.getOperator())
                        .value(ruleReq.getValue())
                        .priority(ruleReq.getPriority())
                        .serveValue(ruleReq.getServeValue())
                        .build();
                flag.getRules().add(rule);
            }
        }

        Flag savedFlag = flagRepository.save(flag);

        auditLogService.logChange(savedFlag.getKey(), "CREATE", username, null, savedFlag);
        sseService.broadcast("flag_created", Map.of("key", savedFlag.getKey(), "name", savedFlag.getName()));

        return savedFlag;
    }

    @Transactional
    public Flag updateFlag(UUID id, FlagRequest request, String username) {
        Flag existingFlag = flagRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Flag not found with id: " + id));

        // Create a deep copy clone of the existing state for audit logging
        Flag oldStateClone = cloneFlag(existingFlag);

        // Update key if it changed (and check unique constraints)
        if (!existingFlag.getKey().equals(request.getKey())) {
            if (flagRepository.existsByKey(request.getKey())) {
                throw new IllegalArgumentException("Flag key '" + request.getKey() + "' already exists");
            }
            // Evict old cache key
            evictCache(existingFlag.getKey());
            existingFlag.setKey(request.getKey());
        }

        existingFlag.setName(request.getName());
        existingFlag.setDescription(request.getDescription());
        existingFlag.setEnabled(request.isEnabled());
        existingFlag.setDefaultOnValue(request.getDefaultOnValue());
        existingFlag.setDefaultOffValue(request.getDefaultOffValue());

        // Update rules collection safely using orphanRemoval structure
        existingFlag.getRules().clear();
        if (request.getRules() != null) {
            for (var ruleReq : request.getRules()) {
                TargetRule rule = TargetRule.builder()
                        .flag(existingFlag)
                        .attribute(ruleReq.getAttribute())
                        .operator(ruleReq.getOperator())
                        .value(ruleReq.getValue())
                        .priority(ruleReq.getPriority())
                        .serveValue(ruleReq.getServeValue())
                        .build();
                existingFlag.getRules().add(rule);
            }
        }

        Flag updatedFlag = flagRepository.save(existingFlag);

        // Evict updated cache key
        evictCache(updatedFlag.getKey());

        auditLogService.logChange(updatedFlag.getKey(), "UPDATE", username, oldStateClone, updatedFlag);
        sseService.broadcast("flag_updated", Map.of("key", updatedFlag.getKey(), "enabled", updatedFlag.isEnabled()));

        return updatedFlag;
    }

    @Transactional
    public Flag toggleFlag(UUID id, boolean enabled, String username) {
        Flag flag = flagRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Flag not found with id: " + id));

        if (flag.isEnabled() == enabled) {
            return flag;
        }

        Flag oldStateClone = cloneFlag(flag);
        flag.setEnabled(enabled);
        Flag savedFlag = flagRepository.save(flag);

        evictCache(savedFlag.getKey());

        String action = enabled ? "TOGGLE_ON" : "TOGGLE_OFF";
        auditLogService.logChange(savedFlag.getKey(), action, username, oldStateClone, savedFlag);
        sseService.broadcast("flag_toggled", Map.of("key", savedFlag.getKey(), "enabled", savedFlag.isEnabled()));

        return savedFlag;
    }

    @Transactional
    public void deleteFlag(UUID id, String username) {
        Flag flag = flagRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Flag not found with id: " + id));

        String key = flag.getKey();
        Flag oldStateClone = cloneFlag(flag);

        flagRepository.delete(flag);
        evictCache(key);

        auditLogService.logChange(key, "DELETE", username, oldStateClone, null);
        sseService.broadcast("flag_deleted", Map.of("key", key));
    }

    /**
     * Evaluates the flag by its key against a context map.
     */
    public EvaluationResponse evaluateFlag(String key, Map<String, String> context) {
        try {
            // Retrieve flag configuration (cached)
            Flag flag = getFlagByKey(key);
            String value = ruleEvaluator.evaluate(flag, context);

            return EvaluationResponse.builder()
                    .flagKey(key)
                    .value(value)
                    .evaluated(true)
                    .build();
        } catch (EntityNotFoundException e) {
            // Return default non-evaluated representation if flag key is missing
            return EvaluationResponse.builder()
                    .flagKey(key)
                    .value("false")
                    .evaluated(false)
                    .build();
        }
    }

    private void evictCache(String key) {
        Cache cache = cacheManager.getCache("flags");
        if (cache != null) {
            cache.evict(key);
            log.info("Evicted cache for key [{}]", key);
        }
    }

    /**
     * Helper to clone Flag configuration for audit logging snapshots.
     */
    private Flag cloneFlag(Flag source) {
        List<TargetRule> rulesCopy = new ArrayList<>();
        Flag target = Flag.builder()
                .id(source.getId())
                .key(source.getKey())
                .name(source.getName())
                .description(source.getDescription())
                .enabled(source.isEnabled())
                .defaultOnValue(source.getDefaultOnValue())
                .defaultOffValue(source.getDefaultOffValue())
                .createdAt(source.getCreatedAt())
                .updatedAt(source.getUpdatedAt())
                .build();

        if (source.getRules() != null) {
            for (TargetRule rule : source.getRules()) {
                rulesCopy.add(TargetRule.builder()
                        .id(rule.getId())
                        .flag(target)
                        .attribute(rule.getAttribute())
                        .operator(rule.getOperator())
                        .value(rule.getValue())
                        .priority(rule.getPriority())
                        .serveValue(rule.getServeValue())
                        .build());
            }
        }
        target.setRules(rulesCopy);
        return target;
    }
}
