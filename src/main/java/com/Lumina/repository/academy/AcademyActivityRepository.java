package com.Lumina.repository.academy;
import com.Lumina.entity.academy.AcademyActivity;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
public interface AcademyActivityRepository extends JpaRepository<AcademyActivity,UUID> { org.springframework.data.domain.Page<AcademyActivity> findByPostId(UUID postId, org.springframework.data.domain.Pageable page); org.springframework.data.domain.Page<AcademyActivity> findByType(String type, org.springframework.data.domain.Pageable page); }
