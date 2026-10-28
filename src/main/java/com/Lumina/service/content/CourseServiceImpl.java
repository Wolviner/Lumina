// com.Lumina.service.content.impl.CourseServiceImpl.java
package com.Lumina.service.content;

import com.Lumina.dto.common.PagedResponse;
import com.Lumina.dto.course.*;
import com.Lumina.entity.content.*;
import com.Lumina.entity.identity.User;
import com.Lumina.exception.ResourceNotFoundException;
import com.Lumina.exception.UnauthorizedException;
import com.Lumina.mapper.CourseMapper;
import com.Lumina.repository.UserRepository;
import com.Lumina.repository.content.CourseRepository;
import com.Lumina.repository.content.CourseSpecification;
import com.Lumina.repository.content.TagRepository;
import com.Lumina.repository.content.CategoryRepository;
import com.Lumina.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class CourseServiceImpl implements CourseService {

    private final CourseRepository courseRepository;
    private final UserRepository userRepository;
    private final TagRepository tagRepository;
    private final CategoryRepository categoryRepository;
    private final CourseMapper courseMapper;
    private final CoursePublication publication;

    private static final Pattern NONLATIN = Pattern.compile("[^\\w-]");
    private static final Pattern WHITESPACE = Pattern.compile("[\\s]");

    @Override
    @Transactional
    public CourseResponse createCourse(CourseCreateRequest request, UUID mentorId) {
        User mentor = userRepository.findById(mentorId)
                .orElseThrow(() -> new ResourceNotFoundException("Mentor not found"));

        // Generate unique slug
        String baseSlug = toSlug(request.getTitle());
        String slug = ensureUniqueSlug(baseSlug);

        // Resolve tags
        Set<Tag> tags = resolveTags(request.getTagIds());

        Course course = Course.builder()
                .title(request.getTitle())
                .slug(slug)
                .description(request.getDescription())
                .shortDescription(request.getShortDescription())
                .mentor(mentor)
                .level(request.getLevel())
                .price(request.getPrice())
                .compareAtPrice(request.getCompareAtPrice())
                .currency(request.getCurrency())
                .thumbnailUrl(request.getThumbnailUrl())
                .previewVideoUrl(request.getPreviewVideoUrl())
                .requirements(request.getRequirements())
                .objectives(request.getObjectives())
                .targetAudience(request.getTargetAudience())
                .tags(tags)
                .status(CourseStatus.DRAFT)
                .language(request.getLanguage() == null ? "en" : request.getLanguage())
                .build();

        // Set category if provided
        if (request.getCategoryId() != null) {
            Category category = categoryRepository.findById(request.getCategoryId())
                    .orElseThrow(() -> new ResourceNotFoundException("Category not found"));
            course.setCategory(category);
        }

        Course saved = courseRepository.saveAndFlush(course);
        log.info("Course created: {} by mentor {}", saved.getId(), mentorId);

        return courseMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public CourseResponse updateCourse(UUID courseId, CourseUpdateRequest request, UUID mentorId) {
        Course course = courseRepository.lockById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found"));

        if (!course.getMentor().getId().equals(mentorId)) {
            throw new UnauthorizedException("You can only update your own courses");
        }

        if (request.getVersion() != null && !request.getVersion().equals(course.getVersion())) {
            throw new org.springframework.orm.ObjectOptimisticLockingFailureException(Course.class, courseId);
        }

        if (request.getTitle() != null && !request.getTitle().equals(course.getTitle())) {
            course.setTitle(request.getTitle());
            // Regenerate slug only if title changed and course not yet published
            if (course.getStatus() == CourseStatus.DRAFT) {
                course.setSlug(ensureUniqueSlug(toSlug(request.getTitle()), courseId));
            }
        }
        if (request.getDescription() != null) course.setDescription(request.getDescription());
        if (request.getShortDescription() != null) course.setShortDescription(request.getShortDescription());
        if (request.getLevel() != null) course.setLevel(request.getLevel());
        if (request.getPrice() != null) course.setPrice(request.getPrice());
        if (request.getCompareAtPrice() != null) course.setCompareAtPrice(request.getCompareAtPrice());
        if (request.getCurrency() != null) course.setCurrency(request.getCurrency());
        if (request.getThumbnailUrl() != null) course.setThumbnailUrl(request.getThumbnailUrl());
        if (request.getPreviewVideoUrl() != null) course.setPreviewVideoUrl(request.getPreviewVideoUrl());
        if (request.getRequirements() != null) course.setRequirements(request.getRequirements());
        if (request.getObjectives() != null) course.setObjectives(request.getObjectives());
        if (request.getTargetAudience() != null) course.setTargetAudience(request.getTargetAudience());
        if (request.getLanguage() != null) course.setLanguage(request.getLanguage());

        if (request.getCategoryId() != null) {
            Category category = categoryRepository.findById(request.getCategoryId())
                    .orElseThrow(() -> new ResourceNotFoundException("Category not found"));
            course.setCategory(category);
        }

        if (request.getTagIds() != null) {
            course.setTags(resolveTags(request.getTagIds()));
        }

        Course updated = courseRepository.saveAndFlush(course);
        return courseMapper.toResponse(updated);
    }

    @Override
    @Transactional
    public void deleteCourse(UUID courseId, UUID mentorId) {
        Course course = courseRepository.lockById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found"));

        if (!course.getMentor().getId().equals(mentorId)) {
            throw new UnauthorizedException("You can only delete your own courses");
        }

        // Preserve lessons and learning history; deleting the entity would cascade to children.
        course.setIsDeleted(true);
        course.setPublishWhenReady(false);
        courseRepository.save(course);
        log.info("Course soft deleted: {}", courseId);
    }

    @Override
    @Transactional(readOnly = true)
    public CourseResponse getCourseById(UUID courseId, UUID currentUserId) {
        Course course = courseRepository.findWithDetailsById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found"));

        // If not published, only mentor or admin can view
        if (!course.isPublished()) {
            if (!SecurityUtils.hasRole("ADMIN") && (currentUserId == null || !course.getMentor().getId().equals(currentUserId))) {
                throw new UnauthorizedException("This course is not published yet");
            }
        }

        return courseMapper.toResponse(course);
    }

    @Override
    @Transactional(readOnly = true)
    public CourseResponse getCourseBySlug(String slug, UUID currentUserId) {
        Specification<Course> spec = (root, query, cb) ->
                cb.equal(root.get("slug"), slug);

        Course course = courseRepository.findOne(spec)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found"));

        if (!course.isPublished()) {
            if (!SecurityUtils.hasRole("ADMIN") && (currentUserId == null || !course.getMentor().getId().equals(currentUserId))) {
                throw new UnauthorizedException("This course is not published yet");
            }
        }

        return courseMapper.toResponse(course);
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<CourseSummaryResponse> searchCourses(CourseSearchRequest request, Pageable pageable) {
        // Default to published only for public search
        if (!SecurityUtils.hasRole("ADMIN")) {
            request.setIsPublished(true);
        }
        if (request.getMinPrice() != null && request.getMaxPrice() != null
                && request.getMinPrice().compareTo(request.getMaxPrice()) > 0) {
            throw new IllegalArgumentException("Minimum price must not exceed maximum price");
        }

        Specification<Course> spec = CourseSpecification.withSearch(request);
        Page<Course> page = courseRepository.findAll(spec, pageable);

        return PagedResponse.<CourseSummaryResponse>builder()
                .content(page.getContent().stream()
                        .map(courseMapper::toSummaryResponse)
                        .collect(Collectors.toList()))
                .pageNumber(page.getNumber())
                .pageSize(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .last(page.isLast())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<CourseSummaryResponse> getMentorCourses(UUID mentorId, Pageable pageable) {
        Page<Course> page = courseRepository.findByMentorId(mentorId, pageable);

        return PagedResponse.<CourseSummaryResponse>builder()
                .content(page.getContent().stream()
                        .map(courseMapper::toSummaryResponse)
                        .collect(Collectors.toList()))
                .pageNumber(page.getNumber())
                .pageSize(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .last(page.isLast())
                .build();
    }

    @Override
    @Transactional
    public CourseResponse publishCourse(UUID courseId, UUID mentorId) {
        Course course = courseRepository.lockById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found"));

        if (!course.getMentor().getId().equals(mentorId)) {
            throw new UnauthorizedException("Not your course");
        }

        if (course.getLessons().isEmpty()) throw new IllegalStateException("Add at least one lesson before requesting publication");
        course.setPublishWhenReady(true);
        publication.tryPublish(course);

        Course saved = courseRepository.saveAndFlush(course);
        return courseMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public CourseResponse cancelPublication(UUID courseId, UUID mentorId) {
        Course course = courseRepository.lockById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found"));
        if (!course.getMentor().getId().equals(mentorId)) throw new UnauthorizedException("Not your course");
        course.setPublishWhenReady(false);
        return courseMapper.toResponse(courseRepository.saveAndFlush(course));
    }

    @Override
    @Transactional
    public CourseResponse archiveCourse(UUID courseId, UUID mentorId) {
        Course course = courseRepository.lockById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found"));

        if (!course.getMentor().getId().equals(mentorId)) {
            throw new UnauthorizedException("Not your course");
        }

        course.setStatus(CourseStatus.ARCHIVED);
        course.setPublishWhenReady(false);
        Course saved = courseRepository.saveAndFlush(course);
        return courseMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isOwner(UUID courseId, UUID userId) {
        return courseRepository.findById(courseId)
                .map(c -> c.getMentor().getId().equals(userId))
                .orElse(false);
    }

    // Helper methods
    private String toSlug(String input) {
        String nowhitespace = WHITESPACE.matcher(input).replaceAll("-");
        String normalized = Normalizer.normalize(nowhitespace, Normalizer.Form.NFD);
        String slug = NONLATIN.matcher(normalized).replaceAll("");
        slug = slug.toLowerCase(Locale.ENGLISH).replaceAll("-{2,}", "-").replaceAll("^-|-$", "");
        return slug.isBlank() ? "course" : slug;
    }

    private String ensureUniqueSlug(String baseSlug) {
        return ensureUniqueSlug(baseSlug, null);
    }

    private String ensureUniqueSlug(String baseSlug, UUID courseId) {
        baseSlug = baseSlug.substring(0, Math.min(baseSlug.length(), 180));
        String slug = baseSlug;
        int counter = 1;
        while (courseId == null ? courseRepository.existsSlugIncludingDeleted(slug)
                : courseRepository.isSlugTaken(slug, courseId)) {
            slug = baseSlug + "-" + counter++;
        }
        return slug;
    }

    private Set<Tag> resolveTags(Set<UUID> tagIds) {
        if (tagIds == null || tagIds.isEmpty()) return Set.of();
        return tagIds.stream()
                .map(id -> tagRepository.findById(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Tag not found: " + id)))
                .collect(Collectors.toSet());
    }
}
