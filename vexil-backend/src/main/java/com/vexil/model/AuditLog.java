package com.vexil.model;

import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;

@Entity
@Table(name = "audit_logs")
@EntityListeners(AuditingEntityListener.class)
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "flag_key", nullable = false, length = 100)
    private String flagKey;

    @Column(nullable = false, length = 50)
    private String action; // CREATE, TOGGLE_ON, TOGGLE_OFF, UPDATE, DELETE

    @Column(name = "modified_by", nullable = false, length = 255)
    private String modifiedBy;

    @Column(name = "previous_state", columnDefinition = "TEXT")
    private String previousState; // JSON snapshot of flag state before update

    @Column(name = "new_state", columnDefinition = "TEXT")
    private String newState; // JSON snapshot of flag state after update

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
