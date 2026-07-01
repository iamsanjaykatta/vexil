package com.vexil.dto;

import com.vexil.model.RuleOperator;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class TargetRuleRequest {

    @NotBlank(message = "Attribute is required")
    private String attribute;

    @NotNull(message = "Operator is required")
    private RuleOperator operator;

    @NotBlank(message = "Comparison value is required")
    private String value;

    @Min(value = 1, message = "Priority must be at least 1")
    private int priority;

    @NotBlank(message = "Serve value is required")
    private String serveValue;
}
