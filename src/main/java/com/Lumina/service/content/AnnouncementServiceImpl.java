package com.Lumina.service.content;

import com.Lumina.dto.content.*;
import com.Lumina.dto.common.PagedResponse;
import com.Lumina.entity.content.*;
import com.Lumina.exception.ResourceNotFoundException;
import com.Lumina.repository.content.AnnouncementRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AnnouncementServiceImpl implements AnnouncementService {
    private final AnnouncementRepository announcements;
    private final ContentAccessService access;

    public PagedResponse<AnnouncementResponse> list(UUID courseId, Pageable pageable) {
        access.requireLearningAccess(access.requireCourse(courseId));
        return PagedResponse.from(announcements.findByCourseId(courseId, pageable).map(this::response));
    }

    public AnnouncementResponse get(UUID courseId, UUID id) {
        access.requireLearningAccess(access.requireCourse(courseId));
        return response(find(courseId, id));
    }

    @Transactional
    public AnnouncementResponse create(UUID courseId, AnnouncementRequest request) {
        Course course = access.requireOwner(courseId);
        Announcement announcement = Announcement.builder().course(course).mentor(course.getMentor()).build();
        apply(announcement, request);
        return response(announcements.saveAndFlush(announcement));
    }

    @Transactional
    public AnnouncementResponse update(UUID courseId, UUID id, AnnouncementRequest request) {
        access.requireOwner(courseId);
        Announcement announcement = find(courseId, id);
        apply(announcement, request);
        return response(announcements.saveAndFlush(announcement));
    }

    @Transactional
    public void delete(UUID courseId, UUID id) {
        access.requireOwner(courseId);
        announcements.delete(find(courseId, id));
    }

    private Announcement find(UUID courseId, UUID id) {
        return announcements.findByIdAndCourseId(id, courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Announcement not found in this course"));
    }

    private void apply(Announcement announcement, AnnouncementRequest request) {
        announcement.setTitle(request.getTitle());
        announcement.setContent(request.getContent());
        announcement.setIsPinned(request.getIsPinned());
    }

    private AnnouncementResponse response(Announcement announcement) {
        return new AnnouncementResponse(announcement.getId(), announcement.getCourse().getId(),
                announcement.getMentor().getId(), announcement.getTitle(), announcement.getContent(),
                announcement.getIsPinned(), announcement.getCreatedAt());
    }
}
