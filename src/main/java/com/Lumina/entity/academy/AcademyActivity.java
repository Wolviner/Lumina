package com.Lumina.entity.academy;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.*;
import java.util.UUID;
import java.time.Instant;
@Entity @Table(name="academy_activity", indexes=@Index(name="idx_academy_activity_time",columnList="createdAt"))
@Getter @Setter @NoArgsConstructor
public class AcademyActivity {
    @Id @UuidGenerator private UUID id;
    @Column(nullable=false) private UUID userId;
    @Column(nullable=false) private String userName;
    @Column(nullable=false) private String type;
    private UUID postId;
    @Column(length=300) private String title;
    @CreationTimestamp private Instant createdAt;
}
