package com.Lumina.entity.learning;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "certificates", indexes = {
        @Index(name = "idx_cert_number", columnList = "certificate_number", unique = true),
        @Index(name = "idx_cert_enrollment", columnList = "enrollment_id", unique = true)
})
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class Certificate {

    @Id
    @UuidGenerator
    @Column(updatable = false, nullable = false)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "enrollment_id", nullable = false)
    private Enrollment enrollment;

    @Column(name = "certificate_number", nullable = false, unique = true, length = 50)
    private String certificateNumber; // LUM-2024-XXXXX (verifiable)

    @Column(name = "template_id", length = 50)
    private String templateId;

    @Column(name = "issued_at", nullable = false)
    @CreationTimestamp
    private Instant issuedAt;

    @Column(name = "pdf_url", length = 500)
    private String pdfUrl;

    @Column(name = "verification_hash", nullable = false, length = 255)
    private String verificationHash; // SHA-256 of cert data for tamper detection
}
