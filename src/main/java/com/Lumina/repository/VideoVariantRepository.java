package com.Lumina.repository;

import com.Lumina.entity.content.VideoVariant;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface VideoVariantRepository extends JpaRepository<VideoVariant, UUID> {
    @org.springframework.transaction.annotation.Transactional
    void deleteByVideoId(UUID videoId);
}
