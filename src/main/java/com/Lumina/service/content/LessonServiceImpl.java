package com.Lumina.service.content;

import com.Lumina.dto.content.*;
import com.Lumina.entity.content.*;
import com.Lumina.exception.ResourceNotFoundException;
import com.Lumina.exception.UnauthorizedException;
import com.Lumina.repository.content.LessonRepository;
import com.Lumina.repository.content.CourseMaterialRepository;
import com.Lumina.repository.VideoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LessonServiceImpl implements LessonService {
    private final LessonRepository lessons;
    private final VideoRepository videos;
    private final CourseMaterialRepository materials;
    private final ContentAccessService access;
    private final com.Lumina.service.VideoUploadService uploads;

    public List<LessonResponse> list(UUID courseId) {
        Course course = access.requireCourse(courseId);
        access.requireVisible(course);
        return lessons.findByCourseIdOrderByPositionAscIdAsc(courseId).stream()
                .filter(lesson -> access.canManage(course) || lesson.getStatus() == LessonStatus.PUBLISHED)
                .map(this::response).toList();
    }

    public LessonResponse get(UUID courseId, UUID lessonId) {
        Course course = access.requireCourse(courseId);
        access.requireVisible(course);
        Lesson lesson = find(courseId, lessonId);
        if (lesson.getStatus() != LessonStatus.PUBLISHED && !access.canManage(course)) {
            throw new UnauthorizedException("This lesson is not published yet");
        }
        return response(lesson);
    }

    @Transactional
    public LessonResponse create(UUID courseId, LessonRequest request) {
        Course course = access.lockOwner(courseId);
        Lesson lesson = Lesson.builder().course(course).build();
        apply(lesson, request);
        lesson = lessons.saveAndFlush(lesson);
        refreshTotals(course);
        return response(lesson);
    }

    @Transactional
    public LessonResponse update(UUID courseId, UUID lessonId, LessonRequest request) {
        Course course = access.lockOwner(courseId);
        Lesson lesson = find(courseId, lessonId);
        apply(lesson, request);
        lessons.saveAndFlush(lesson);
        refreshTotals(course);
        return response(lesson);
    }

    @Transactional
    public void delete(UUID courseId, UUID lessonId) {
        Course course = access.lockOwner(courseId);
        Lesson lesson = find(courseId, lessonId);
        if (lesson.getVideo() != null && lesson.getVideo().getStatus() == VideoStatus.PROCESSING)
            throw new IllegalStateException("Wait for processing to finish before deleting this lesson");
        if (lesson.getVideo() != null) uploads.remove(lesson.getVideo().getId());
        course.setPublishWhenReady(false);
        // Retain course-wide resources when their lesson is removed.
        materials.findByLessonId(lessonId).forEach(material -> material.setLesson(null));
        materials.flush();
        lessons.delete(lesson);
        lessons.flush();
        refreshTotals(course);
    }

    private Lesson find(UUID courseId, UUID id) {
        return lessons.findByIdAndCourseId(id, courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Lesson not found in this course"));
    }

    private void apply(Lesson lesson, LessonRequest request) {
        lesson.setTitle(request.getTitle());
        lesson.setDescription(request.getDescription());
        lesson.setPosition(request.getPosition());
        lesson.setIsFreePreview(request.getIsFreePreview());
        lesson.setStatus(request.getStatus());
        if (request.getVideoId() != null) {
            Video video = videos.lockById(request.getVideoId())
                    .orElseThrow(() -> new ResourceNotFoundException("Video not found"));
            if (video.getLesson() != null && !video.getLesson().getId().equals(lesson.getId())) {
                throw new IllegalStateException("Video is already attached to another lesson");
            }
            if (lesson.getVideo() != null && !lesson.getVideo().getId().equals(video.getId())) {
                throw new IllegalStateException("Remove the existing lesson video before replacing it");
            }
            if (video.getLesson() == null && !lesson.getCourse().getMentor().getId().equals(video.getUploadedBy())) {
                throw new UnauthorizedException("This video was uploaded by another mentor");
            }
            video.setLesson(lesson);
            lesson.setVideo(video);
            lesson.setDurationSeconds(video.getDurationSeconds());
        }
        if (lesson.getStatus() == LessonStatus.PUBLISHED
                && (lesson.getVideo() == null || lesson.getVideo().getStatus() != VideoStatus.READY)) {
            throw new IllegalStateException("A published lesson requires a ready video");
        }
    }

    private void refreshTotals(Course course) {
        List<Lesson> content = lessons.findByCourseIdOrderByPositionAscIdAsc(course.getId());
        course.setTotalLessons(content.size());
        course.setTotalDurationSeconds(content.stream().mapToInt(lesson ->
                lesson.getDurationSeconds() == null ? 0 : lesson.getDurationSeconds()).sum());
    }

    private LessonResponse response(Lesson lesson) {
        return new LessonResponse(lesson.getId(), lesson.getCourse().getId(), lesson.getTitle(),
                lesson.getDescription(), lesson.getPosition(), lesson.getIsFreePreview(), lesson.getStatus(),
                lesson.getDurationSeconds(), lesson.getVideo() == null ? null : lesson.getVideo().getId(), lesson.getCreatedAt());
    }
}
