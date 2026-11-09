package com.Lumina.entity.academy;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UuidGenerator;
import java.util.UUID;

@Entity @Table(name="academy_batches") @Getter @Setter @NoArgsConstructor
public class Batch {
    @Id @UuidGenerator private UUID id;
    @Column(nullable=false, unique=true, length=100) private String name;
    @Version private Long version;
}
