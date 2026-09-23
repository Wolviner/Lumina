package com.Lumina.entity.content;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UuidGenerator;

import java.util.UUID;

@Entity
@Table(name = "video_variants", indexes = {
        @Index(name = "idx_variant_video", columnList = "video_id")
})
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class VideoVariant {

    @Id
    @UuidGenerator
    @Column(updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "video_id", nullable = false)
    private Video video;

    @Column(nullable = false, length = 10)
    private String quality; // 1080p, 720p, 480p

    @Column(name = "object_key", nullable = false, length = 500)
    private String objectKey; // Storage path for this quality

    @Column(name = "bandwidth")
    private Integer bandwidth; // Bits per second for adaptive streaming

    @Column(nullable = false)
    private Integer width;

    @Column(nullable = false)
    private Integer height;
}