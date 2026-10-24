package com.Lumina.service.content;

import com.Lumina.dto.content.*;
import com.Lumina.entity.content.*;
import com.Lumina.exception.ResourceNotFoundException;
import com.Lumina.exception.UnauthorizedException;
import com.Lumina.repository.content.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import io.minio.MinioClient;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.http.Method;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MaterialServiceImpl implements MaterialService {
    private final CourseMaterialRepository materials;
    private final LessonRepository lessons;
    private final ContentAccessService access;
    private final MinioClient minioClient;
    @org.springframework.beans.factory.annotation.Value("${storage.bucket}")
    private String uploadBucket;

    @Transactional
    public MaterialDownloadResponse download(UUID courseId, UUID id) {
        Course course = access.requireCourse(courseId);
        CourseMaterial material = find(courseId, id);
        requirePublishedLesson(course, material);
        if (material.getAccessType() == AccessType.FREE) access.requireVisible(course);
        else access.requireLearningAccess(course);
        if (!Boolean.TRUE.equals(material.getIsDownloadable())) {
            throw new UnauthorizedException("This material is not downloadable");
        }
        try {
            int expiry = 300;
            String url = minioClient.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .method(Method.GET).bucket(material.getBucketName()).object(material.getObjectKey())
                    .expiry(expiry).extraQueryParams(java.util.Map.of("response-content-disposition",
                            "attachment; filename=\"" + material.getObjectKey().substring(material.getObjectKey().lastIndexOf('/')+1).replaceAll("[^a-zA-Z0-9._-]","_") + "\"")).build());
            materials.incrementDownloadCount(id);
            return new MaterialDownloadResponse(url, expiry);
        } catch (Exception ex) {
            throw new RuntimeException("Unable to generate material download URL", ex);
        }
    }

    public List<MaterialResponse> list(UUID courseId) {
        Course course = access.requireCourse(courseId);
        access.requireVisible(course);
        return materials.findByCourseIdOrderByCreatedAtDesc(courseId).stream()
                .filter(material -> access.canManage(course) || material.getLesson() == null || material.getLesson().getStatus() == LessonStatus.PUBLISHED)
                .map(this::response).toList();
    }

    public MaterialResponse get(UUID courseId, UUID id) {
        Course course = access.requireCourse(courseId);
        CourseMaterial material = find(courseId, id);
        requirePublishedLesson(course, material);
        if (material.getAccessType() == AccessType.FREE) access.requireVisible(course);
        else access.requireLearningAccess(course);
        return response(material);
    }

    @Transactional
    public MaterialResponse create(UUID courseId, MaterialRequest request) {
        CourseMaterial material = CourseMaterial.builder().course(access.requireOwner(courseId)).build();
        apply(material, request);
        return response(materials.saveAndFlush(material));
    }

    @Transactional
    public MaterialResponse update(UUID courseId, UUID id, MaterialRequest request) {
        access.requireOwner(courseId);
        CourseMaterial material = find(courseId, id);
        apply(material, request);
        return response(materials.saveAndFlush(material));
    }

    @Transactional
    public void delete(UUID courseId, UUID id) {
        access.requireOwner(courseId);
        materials.delete(find(courseId, id));
    }

    private CourseMaterial find(UUID courseId, UUID id) {
        return materials.findByIdAndCourseId(id, courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Material not found in this course"));
    }

    private void requirePublishedLesson(Course course, CourseMaterial material) {
        if (!access.canManage(course) && material.getLesson() != null && material.getLesson().getStatus() != LessonStatus.PUBLISHED)
            throw new UnauthorizedException("This lesson resource is not published");
    }

    private void apply(CourseMaterial material, MaterialRequest request) {
        Lesson lesson = request.getLessonId() == null ? null : lessons
                .findByIdAndCourseId(request.getLessonId(), material.getCourse().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Lesson not found in this course"));
        material.setLesson(lesson);
        if (!java.util.Objects.equals(uploadBucket, request.getBucketName()) || request.getObjectKey() == null
                || !request.getObjectKey().startsWith("materials/" + material.getCourse().getId() + "/")
                || request.getObjectKey().contains("..")) {
            throw new IllegalArgumentException("Material files must belong to this course's upload directory");
        }
        material.setTitle(request.getTitle());
        material.setDescription(request.getDescription());
        material.setFileType(request.getFileType());
        material.setBucketName(request.getBucketName());
        material.setObjectKey(request.getObjectKey());
        material.setFileSizeBytes(request.getFileSizeBytes());
        material.setIsDownloadable(request.getIsDownloadable());
        material.setAccessType(request.getAccessType());
    }

    private MaterialResponse response(CourseMaterial material) {
        return new MaterialResponse(material.getId(), material.getCourse().getId(),
                material.getLesson() == null ? null : material.getLesson().getId(), material.getTitle(),
                material.getDescription(), material.getFileType(), material.getFileSizeBytes(),
                material.getIsDownloadable(), material.getAccessType(), material.getCreatedAt());
    }
}
