package com.vexil.rules;

import com.vexil.model.Flag;
import com.vexil.model.RuleOperator;
import com.vexil.model.TargetRule;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Component
public class RuleEvaluator {

    /**
     * Evaluates a Flag against a user context map and returns the resolved string value.
     *
     * @param flag    The feature flag configuration
     * @param context The user/client attributes context
     * @return The evaluated flag value (string)
     */
    public String evaluate(Flag flag, Map<String, String> context) {
        if (!flag.isEnabled()) {
            return flag.getDefaultOffValue();
        }

        if (flag.getRules() != null && !flag.getRules().isEmpty()) {
            for (TargetRule rule : flag.getRules()) {
                if (matchesRule(rule, flag.getKey(), context)) {
                    log.debug("Flag [{}] evaluated to serve value [{}] due to matched rule [{} {} {}]",
                            flag.getKey(), rule.getServeValue(), rule.getAttribute(), rule.getOperator(), rule.getValue());
                    return rule.getServeValue();
                }
            }
        }

        return flag.getDefaultOnValue();
    }

    private boolean matchesRule(TargetRule rule, String flagKey, Map<String, String> context) {
        String attribute = rule.getAttribute();
        String contextValue = context.get(attribute);

        // If the context does not contain the required attribute, the rule fails (except for special cases if any)
        if (contextValue == null) {
            return false;
        }

        RuleOperator operator = rule.getOperator();
        String ruleValue = rule.getValue();

        try {
            switch (operator) {
                case EQUALS:
                    return contextValue.equalsIgnoreCase(ruleValue);
                case NOT_EQUALS:
                    return !contextValue.equalsIgnoreCase(ruleValue);
                case IN:
                    return getCommaSeparatedValues(ruleValue).contains(contextValue.toLowerCase());
                case NOT_IN:
                    return !getCommaSeparatedValues(ruleValue).contains(contextValue.toLowerCase());
                case GREATER_THAN:
                    return Double.parseDouble(contextValue) > Double.parseDouble(ruleValue);
                case LESS_THAN:
                    return Double.parseDouble(contextValue) < Double.parseDouble(ruleValue);
                case PERCENT:
                    return isWithinRollout(flagKey, contextValue, ruleValue);
                default:
                    log.warn("Unknown rule operator: {}", operator);
                    return false;
            }
        } catch (NumberFormatException e) {
            log.warn("Failed to parse numerical value for comparison in rule evaluation. Attribute: {}, Rule Value: {}, Context Value: {}",
                    attribute, ruleValue, contextValue);
            return false;
        } catch (Exception e) {
            log.error("Error evaluating rule: ", e);
            return false;
        }
    }

    private Set<String> getCommaSeparatedValues(String csv) {
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .map(String::toLowerCase)
                .collect(Collectors.toSet());
    }

    /**
     * Determines whether the user falls inside the percentage rollout bucket.
     * Uses SHA-256 to consistently hash (flagKey + ":" + contextValue) to a value between 0-99.
     */
    private boolean isWithinRollout(String flagKey, String contextValue, String rolloutPercentageStr) {
        try {
            int rolloutPercentage = Integer.parseInt(rolloutPercentageStr);
            if (rolloutPercentage <= 0) return false;
            if (rolloutPercentage >= 100) return true;

            String hashInput = flagKey + ":" + contextValue;
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = md.digest(hashInput.getBytes(StandardCharsets.UTF_8));
            
            // Convert first 4 bytes of hash to a positive integer and get bucket from 0 to 99
            int hashCode = ByteBuffer.wrap(hashBytes).getInt();
            int bucket = Math.abs(hashCode) % 100;

            return bucket < rolloutPercentage;
        } catch (NoSuchAlgorithmException | NumberFormatException e) {
            log.error("Error evaluating percentage rollout", e);
            return false;
        }
    }
}
