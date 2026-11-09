package com.Lumina.entity.academy;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.*;
import java.util.UUID;
import java.time.Instant;
/** Durable notification delivery; the provider must honour the Idempotency-Key header. */
@Entity @Table(name="academy_email_outbox") @Getter @Setter @NoArgsConstructor
public class AcademyEmail {
    @Id @UuidGenerator private UUID id;
    @Column(nullable=false) private String recipient;
    @Column(nullable=false,length=250) private String subject;
    @Column(nullable=false,length=12000) private String body;
    private boolean sent;
    private int attempts;
    @CreationTimestamp private Instant createdAt;
}
