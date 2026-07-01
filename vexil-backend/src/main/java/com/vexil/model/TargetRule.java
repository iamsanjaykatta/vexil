package com.vexil.model;

import com.fasterxml.jackson.annotation.JsonBackReference;
import jakarta.persistence.*;
import lombok.*;
import java.util.UUID;

@Entity
@Table(name = "target_rules")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = "flag")
public class TargetRule {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "flag_id", nullable = false)
    @JsonBackReference
    private Flag flag;

    @Column(nullable = false, length = 100)
    private String attribute; // e.g., 'country', 'email', 'userId'

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private RuleOperator operator; // EQUALS, IN, GREATER_THAN, PERCENT, etc.

    @Column(nullable = false, length = 1000)
    private String value; // e.g., 'US,CA', '20' (for 20% rollout)

    @Column(nullable = false)
    private int priority; // Rules evaluated in ascending priority order (1 first)

    @Column(name = "serve_value", nullable = false, length = 100)
    private String serveValue; // e.g., 'true', 'false', 'v2'
}
