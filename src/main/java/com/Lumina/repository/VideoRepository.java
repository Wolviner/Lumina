package com.Lumina.repository;

import com.Lumina.entity.content.Video;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface VideoRepository extends JpaRepository<Video, UUID> {
    @org.springframework.transaction.annotation.Transactional
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("update Video v set v.status = com.Lumina.entity.content.VideoStatus.PROCESSING, v.processingError = null where v.id = :id and v.status in (com.Lumina.entity.content.VideoStatus.UPLOADING, com.Lumina.entity.content.VideoStatus.FAILED)")
    int claimProcessing(@org.springframework.data.repository.query.Param("id") UUID id);
}
