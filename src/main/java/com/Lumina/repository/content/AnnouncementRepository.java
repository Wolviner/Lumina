package com.Lumina.repository.content;

import com.Lumina.entity.content.Announcement;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface AnnouncementRepository extends JpaRepository<Announcement, UUID> {
    Page<Announcement> findByCourseId(UUID courseId, Pageable pageable);
    Optional<Announcement> findByIdAndCourseId(UUID id, UUID courseId);
}
