package com.vexil.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import java.util.ArrayList;
import java.util.List;

@Data
public class FlagRequest {

    @NotBlank(message = "Flag key is required")
    @Pattern(regexp = "^[a-zA-Z0-9-_]+$", message = "Flag key must contain only alphanumeric characters, dashes, or underscores")
    private String key;

    @NotBlank(message = "Flag name is required")
    private String name;

    private String description;

    private boolean enabled;

    @NotBlank(message = "Default ON value is required")
    private String defaultOnValue;

    @NotBlank(message = "Default OFF value is required")
    private String defaultOffValue;

    @Valid
    private List<TargetRuleRequest> rules = new ArrayList<>();
}
