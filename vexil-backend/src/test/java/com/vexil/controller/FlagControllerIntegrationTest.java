package com.vexil.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vexil.dto.EvaluationResponse;
import com.vexil.dto.FlagRequest;
import com.vexil.dto.TargetRuleRequest;
import com.vexil.model.Flag;
import com.vexil.model.RuleOperator;
import com.vexil.model.User;
import com.vexil.model.UserRole;
import com.vexil.repository.FlagRepository;
import com.vexil.repository.UserRepository;
import com.vexil.util.JwtUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class FlagControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private FlagRepository flagRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${app.sdk.api-key}")
    private String sdkApiKey;

    private String adminToken;
    private String operatorToken;

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();
        flagRepository.deleteAll();

        // Seed users
        User admin = User.builder()
                .username("test_admin")
                .password(passwordEncoder.encode("password"))
                .role(UserRole.ROLE_ADMIN)
                .build();
        userRepository.save(admin);

        User operator = User.builder()
                .username("test_operator")
                .password(passwordEncoder.encode("password"))
                .role(UserRole.ROLE_OPERATOR)
                .build();
        userRepository.save(operator);

        // Generate tokens
        adminToken = jwtUtils.generateToken("test_admin", "ROLE_ADMIN");
        operatorToken = jwtUtils.generateToken("test_operator", "ROLE_OPERATOR");
    }

    @Test
    void testCreateFlag_AdminSuccess() throws Exception {
        FlagRequest request = new FlagRequest();
        request.setKey("new-feature");
        request.setName("New Feature Flag");
        request.setEnabled(true);
        request.setDefaultOnValue("true");
        request.setDefaultOffValue("false");

        mockMvc.perform(post("/api/v1/flags")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.key", is("new-feature")))
                .andExpect(jsonPath("$.name", is("New Feature Flag")))
                .andExpect(jsonPath("$.enabled", is(true)));
    }

    @Test
    void testCreateFlag_OperatorForbidden() throws Exception {
        FlagRequest request = new FlagRequest();
        request.setKey("new-feature");
        request.setName("New Feature Flag");
        request.setEnabled(true);
        request.setDefaultOnValue("true");
        request.setDefaultOffValue("false");

        mockMvc.perform(post("/api/v1/flags")
                        .header("Authorization", "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    @Test
    void testEvaluateFlag_ViaSdkApiKey_Success() throws Exception {
        // Seed active flag with targeting rules
        Flag flag = Flag.builder()
                .key("payment-v2")
                .name("Payment V2 Rollout")
                .enabled(true)
                .defaultOnValue("false")
                .defaultOffValue("false")
                .build();

        TargetRuleRequest ruleRequest = new TargetRuleRequest();
        ruleRequest.setAttribute("country");
        ruleRequest.setOperator(RuleOperator.EQUALS);
        ruleRequest.setValue("IN");
        ruleRequest.setPriority(1);
        ruleRequest.setServeValue("true");

        // Map rule back to entity
        com.vexil.model.TargetRule rule = com.vexil.model.TargetRule.builder()
                .flag(flag)
                .attribute("country")
                .operator(RuleOperator.EQUALS)
                .value("IN")
                .priority(1)
                .serveValue("true")
                .build();
        flag.setRules(List.of(rule));
        flagRepository.save(flag);

        // Call SDK evaluation matching rule
        mockMvc.perform(get("/api/v1/sdk/eval")
                        .header("X-API-Key", sdkApiKey)
                        .param("flagKey", "payment-v2")
                        .param("country", "IN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value", is("true")))
                .andExpect(jsonPath("$.evaluated", is(true)));

        // Call SDK evaluation NOT matching rule (falls back to default ON = "false")
        mockMvc.perform(get("/api/v1/sdk/eval")
                        .header("X-API-Key", sdkApiKey)
                        .param("flagKey", "payment-v2")
                        .param("country", "US"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value", is("false")))
                .andExpect(jsonPath("$.evaluated", is(true)));
    }

    @Test
    void testEvaluateFlag_NoApiKey_Unauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/sdk/eval")
                        .param("flagKey", "payment-v2")
                        .param("country", "IN"))
                .andExpect(status().isForbidden());
    }
}
