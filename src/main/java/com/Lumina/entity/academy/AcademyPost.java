package com.Lumina.entity.academy;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UuidGenerator;
import java.time.*;
import java.util.*;

/** Academy content is independent of the public course catalogue. */
@Entity @Table(name="academy_posts", indexes=@Index(name="idx_academy_post_kind",columnList="kind"))
@Getter @Setter @NoArgsConstructor
public class AcademyPost {
    public enum Kind { RECORDING, NOTE, LIBRARY, UPDATE, LIVE_CLASS, TIMETABLE, EXAM }
    @Id @UuidGenerator private UUID id;
    @Version private Long version;
    @Enumerated(EnumType.STRING) @Column(nullable=false) private Kind kind;
    @Column(nullable=false,length=200) private String title;
    @Column(length=120) private String subject;
    @Column(length=80) private String category;
    @Column(length=10000) private String description;
    @Column(length=1500) private String link;
    private LocalDate date;
    private Instant startsAt;
    private Instant availableUntil;
    private Instant questionReleaseAt;
    private Instant answerReleaseAt;
    private UUID videoId;
    private UUID assetId;
    private UUID answerAssetId;
    private Integer totalMarks;
    private boolean resultsPublished;
    private boolean cancelled;
    private Integer weekday;
    private LocalTime time;
    private String mode;
    private UUID seriesId;
    @ElementCollection @CollectionTable(name="academy_post_batches") private Set<UUID> batchIds=new HashSet<>();
    @ElementCollection @CollectionTable(name="academy_post_students") private Set<UUID> studentIds=new HashSet<>();
    @CreationTimestamp private Instant createdAt;
}
