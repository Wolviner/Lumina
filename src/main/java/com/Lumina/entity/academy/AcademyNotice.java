package com.Lumina.entity.academy;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.*;
import java.util.UUID;
import java.time.Instant;
@Entity @Table(name="academy_notices") @Getter @Setter @NoArgsConstructor
public class AcademyNotice {
    @Id @UuidGenerator private UUID id;
    @Column(nullable=false) private UUID userId;
    private UUID postId;
    private String type;
    private String title;
    private boolean read;
    @CreationTimestamp private Instant createdAt;
}
