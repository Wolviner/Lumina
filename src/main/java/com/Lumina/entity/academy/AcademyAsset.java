package com.Lumina.entity.academy;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UuidGenerator;
import java.util.UUID;
@Entity @Table(name="academy_assets") @Getter @Setter @NoArgsConstructor
public class AcademyAsset {
    @Id @UuidGenerator private UUID id;
    @Column(nullable=false) private UUID uploadedBy;
    @Column(nullable=false) private String filename;
    @com.fasterxml.jackson.annotation.JsonIgnore @Column(nullable=false) private String objectKey;
    private String contentType;
    private long sizeBytes;
}
