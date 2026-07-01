package com.vexil.rules;

import com.vexil.model.Flag;
import com.vexil.model.RuleOperator;
import com.vexil.model.TargetRule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class RuleEvaluatorTest {

    private RuleEvaluator ruleEvaluator;
    private Flag testFlag;
    private Map<String, String> userContext;

    @BeforeEach
    void setUp() {
        ruleEvaluator = new RuleEvaluator();
        userContext = new HashMap<>();

        // Set up base flag: enabled, default ON value = "true", default OFF value = "false"
        testFlag = Flag.builder()
                .key("test-flag")
                .name("Test Flag")
                .enabled(true)
                .defaultOnValue("true")
                .defaultOffValue("false")
                .rules(new ArrayList<>())
                .build();
    }

    @Test
    void testEvaluate_DisabledFlag_ShouldReturnDefaultOff() {
        testFlag.setEnabled(false);
        String result = ruleEvaluator.evaluate(testFlag, userContext);
        assertEquals("false", result);
    }

    @Test
    void testEvaluate_NoRulesMatch_ShouldReturnDefaultOn() {
        String result = ruleEvaluator.evaluate(testFlag, userContext);
        assertEquals("true", result);
    }

    @Test
    void testEvaluate_EqualsOperator_Match() {
        TargetRule rule = TargetRule.builder()
                .attribute("country")
                .operator(RuleOperator.EQUALS)
                .value("US")
                .serveValue("variant-US")
                .priority(1)
                .build();
        testFlag.getRules().add(rule);

        userContext.put("country", "US");
        String result = ruleEvaluator.evaluate(testFlag, userContext);
        assertEquals("variant-US", result);
    }

    @Test
    void testEvaluate_EqualsOperator_NoMatch() {
        TargetRule rule = TargetRule.builder()
                .attribute("country")
                .operator(RuleOperator.EQUALS)
                .value("US")
                .serveValue("variant-US")
                .priority(1)
                .build();
        testFlag.getRules().add(rule);

        userContext.put("country", "CA");
        String result = ruleEvaluator.evaluate(testFlag, userContext);
        assertEquals("true", result); // Falls back to default ON
    }

    @Test
    void testEvaluate_InOperator_Match() {
        TargetRule rule = TargetRule.builder()
                .attribute("country")
                .operator(RuleOperator.IN)
                .value("US, CA, IN")
                .serveValue("variant-americas-asia")
                .priority(1)
                .build();
        testFlag.getRules().add(rule);

        userContext.put("country", "CA");
        String result = ruleEvaluator.evaluate(testFlag, userContext);
        assertEquals("variant-americas-asia", result);
    }

    @Test
    void testEvaluate_GreaterThanOperator_Match() {
        TargetRule rule = TargetRule.builder()
                .attribute("age")
                .operator(RuleOperator.GREATER_THAN)
                .value("18")
                .serveValue("adult")
                .priority(1)
                .build();
        testFlag.getRules().add(rule);

        userContext.put("age", "21");
        String result = ruleEvaluator.evaluate(testFlag, userContext);
        assertEquals("adult", result);
    }

    @Test
    void testEvaluate_LessThanOperator_Match() {
        TargetRule rule = TargetRule.builder()
                .attribute("age")
                .operator(RuleOperator.LESS_THAN)
                .value("18")
                .serveValue("child")
                .priority(1)
                .build();
        testFlag.getRules().add(rule);

        userContext.put("age", "12");
        String result = ruleEvaluator.evaluate(testFlag, userContext);
        assertEquals("child", result);
    }

    @Test
    void testEvaluate_PercentRollout_Deterministic() {
        TargetRule rule = TargetRule.builder()
                .attribute("userId")
                .operator(RuleOperator.PERCENT)
                .value("30") // 30% rollout
                .serveValue("beta-serve")
                .priority(1)
                .build();
        testFlag.getRules().add(rule);

        // Test with multiple users. Ensure distribution is consistent
        int matchCount = 0;
        int totalUsers = 1000;
        for (int i = 0; i < totalUsers; i++) {
            Map<String, String> ctx = new HashMap<>();
            ctx.put("userId", "user_" + i);
            String result = ruleEvaluator.evaluate(testFlag, ctx);
            if ("beta-serve".equals(result)) {
                matchCount++;
            }
        }

        // With 1000 users and a uniform SHA-256 hash, we expect around 300 matches (+/- 5% statistical variance)
        double ratio = (double) matchCount / totalUsers;
        System.out.println("Rollout matched ratio: " + ratio + " (" + matchCount + "/" + totalUsers + ")");
        assertEquals(0.30, ratio, 0.05, "Rollout distribution should be roughly 30%");

        // Verify determinism: evaluating the same user context multiple times yields the same result
        userContext.put("userId", "user_abc");
        String first = ruleEvaluator.evaluate(testFlag, userContext);
        String second = ruleEvaluator.evaluate(testFlag, userContext);
        assertEquals(first, second);
    }
}
