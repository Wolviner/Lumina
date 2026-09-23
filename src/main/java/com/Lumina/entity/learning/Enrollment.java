package com.Lumina.entity.learning;

import com.Lumina.entity.content.Course;
import com.Lumina.entity.identity.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;
import org.hibernate.annotations.JdbcTypeCode;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Entity
@Table(name = "enrollments", indexes = {
        @Index(name = "idx_enrollment_user_course", columnList = "user_id, course_id", unique = true),
        @Index(name = "idx_enrollment_status", columnList = "status"),
        @Index(name = "idx_enrollment_user", columnList = "user_id")
})
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class Enrollment {

    @Id
    @UuidGenerator
    @Column(updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User student;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private EnrollmentStatus status = EnrollmentStatus.ACTIVE;

    @Column(name = "price_paid", nullable = false, precision = 10, scale = 2)
    private BigDecimal pricePaid;

    @Column(nullable = false, length = 3)
    @Builder.Default
    private String currency = "USD";

    @Column(name = "enrolled_at", nullable = false, updatable = false)
    @CreationTimestamp
    private Instant enrolledAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "expires_at")
    private Instant expiresAt; // For subscription-based access

    @Column(name = "last_accessed_at")
    @UpdateTimestamp
    private Instant lastAccessedAt;

    @Column(name = "overall_progress_percent")
    @Builder.Default
    private Integer overallProgressPercent = 0;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private EnrollmentSource source = EnrollmentSource.DIRECT;

    @Column(name = "coupon_code", length = 50)
    private String couponCode; // Denormalized for audit

    @Column(name = "transaction_reference", length = 100)
    private String transactionReference;

    @OneToMany(mappedBy = "enrollment", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<WatchProgress> watchProgresses = new ArrayList<>();

    @OneToOne(mappedBy = "enrollment", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private Certificate certificate;

    // Helper: is access currently valid?
    public boolean hasActiveAccess() {
        if (status != EnrollmentStatus.ACTIVE) return false;
        if (expiresAt != null && Instant.now().isAfter(expiresAt)) return false;
        return true;
    }
}

