package com.Lumina.entity.academy;
import jakarta.persistence.*;
import lombok.*;
import java.util.*;
@Entity @Table(name="academy_preferences") @Getter @Setter @NoArgsConstructor
public class AcademyPreference {
    @Id private UUID userId;
    @ElementCollection @CollectionTable(name="academy_muted_categories") private Set<String> muted=new HashSet<>();
}
