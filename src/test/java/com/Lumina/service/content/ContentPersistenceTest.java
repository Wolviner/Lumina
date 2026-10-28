package com.Lumina.service.content;

import com.Lumina.dto.content.*;
import com.Lumina.dto.course.*;
import com.Lumina.entity.content.*;
import com.Lumina.entity.identity.*;
import com.Lumina.exception.ResourceNotFoundException;
import com.Lumina.repository.UserRepository;
import com.Lumina.repository.VideoRepository;
import com.Lumina.repository.content.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "media.pipeline.enabled=false")
@Transactional
class ContentPersistenceTest {
    @Autowired UserRepository users;
    @Autowired VideoRepository videos;
    @Autowired CourseRepository courses;
    @Autowired LessonRepository lessons;
    @Autowired CourseService courseService;
    @Autowired LessonService lessonService;
    @Autowired CategoryService categoryService;
    @Autowired TagService tagService;
    @Autowired MaterialService materialService;
    @Autowired AnnouncementService announcementService;
    @Autowired EntityManager entityManager;
    @Autowired com.Lumina.controller.content.CategoryController categoryController;
    @Autowired com.Lumina.controller.content.LessonController lessonController;
    @Autowired com.Lumina.controller.content.CourseImportController importer;
    UUID owner;
    UUID courseId;

    @BeforeEach void setup() {
        User user = users.saveAndFlush(User.builder().email(UUID.randomUUID() + "@example.test")
                .fullName("Content test mentor").roles(Set.of(RoleType.MENTOR)).build());
        owner = user.getId();
        ContentTestSupport.authenticate(owner, "MENTOR");
        CourseCreateRequest request = new CourseCreateRequest();
        request.setTitle("Test " + UUID.randomUUID()); request.setDescription("Test course");
        request.setPrice(BigDecimal.ZERO); request.setLevel(CourseLevel.BEGINNER);
        courseId = courseService.createCourse(request, owner).getId();
    }

    @AfterEach void clearSecurity() { SecurityContextHolder.clearContext(); }

    @Test void controllerRolesAreEnforcedBySpring() {
        CategoryRequest request = new CategoryRequest(); request.setName("Denied"); request.setSlug("denied");
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> categoryController.create(request));
        ContentTestSupport.authenticate(owner, "STUDENT");
        LessonRequest lesson = new LessonRequest(); lesson.setTitle("Denied");
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> lessonController.create(courseId, lesson));
    }

    @Test void publicSearchOnlyReturnsPublishedCourses() {
        String title = courseService.getCourseById(courseId, owner).getTitle();
        CourseSearchRequest request = new CourseSearchRequest(); request.setQuery(title); request.setIsPublished(false);
        assertEquals(0, courseService.searchCourses(request, org.springframework.data.domain.PageRequest.of(0, 12)).getTotalElements());
        readyVideoPublishesLessonAndUpdatesCourseTotals();
        entityManager.flush(); entityManager.clear();
        courseService.publishCourse(courseId, owner);
        assertEquals(1, courseService.searchCourses(request, org.springframework.data.domain.PageRequest.of(0, 12)).getTotalElements());
    }

    @Test void updatedResponseContainsPersistedVersion() {
        CourseResponse before = courseService.getCourseById(courseId, owner);
        CourseUpdateRequest request = new CourseUpdateRequest();
        request.setVersion(before.getVersion()); request.setTitle("Updated " + UUID.randomUUID());
        CourseResponse updated = courseService.updateCourse(courseId, request, owner);
        assertTrue(updated.getVersion() > before.getVersion());
        assertThrows(ObjectOptimisticLockingFailureException.class,
                () -> courseService.updateCourse(courseId, request, owner));
    }

    @Test void softDeleteHidesCourseAndPreservesLessonAndSlug() {
        LessonRequest request = new LessonRequest(); request.setTitle("Draft lesson");
        LessonResponse lesson = lessonService.create(courseId, request);
        String slug = courseService.getCourseById(courseId, owner).getSlug();
        courseService.deleteCourse(courseId, owner);
        entityManager.flush(); entityManager.clear();
        assertTrue(courses.findById(courseId).isEmpty());
        assertTrue(lessons.findById(lesson.id()).isPresent());
        assertTrue(courses.existsSlugIncludingDeleted(slug));
        assertFalse(courses.isSlugTaken(slug, courseId));
    }

    @Test void readyVideoPublishesLessonAndUpdatesCourseTotals() {
        Video video = videos.saveAndFlush(Video.builder().bucketName("test").uploadedBy(owner)
                .status(VideoStatus.READY).durationSeconds(75).build());
        LessonRequest request = new LessonRequest(); request.setTitle("Published lesson");
        request.setVideoId(video.getId()); request.setStatus(LessonStatus.PUBLISHED);
        LessonResponse lesson = lessonService.create(courseId, request);
        entityManager.flush(); entityManager.clear();
        assertEquals(lesson.id(), videos.findById(video.getId()).orElseThrow().getLesson().getId());
        CourseResponse course = courseService.getCourseById(courseId, owner);
        assertEquals(1, course.getTotalLessons());
        assertEquals(75, course.getTotalDurationSeconds());
    }

    @Test void folderReimportReusesLessonsAndPreservesMentorTitles() {
        var manifest=new com.Lumina.controller.content.CourseImportController.Manifest(List.of(
                new com.Lumina.controller.content.CourseImportController.Input("Course/01 Intro.mp4","Introduction"),
                new com.Lumina.controller.content.CourseImportController.Input("Course/02 State.mp4","State")));
        var first=importer.importVideos(courseId,manifest);
        var second=importer.importVideos(courseId,manifest);
        assertEquals(first.stream().map(item -> item.lessonId()).toList(),second.stream().map(item -> item.lessonId()).toList());
        assertEquals(2,lessons.findByCourseIdOrderByPositionAscIdAsc(courseId).size());
        assertEquals("Introduction",second.getFirst().title());
        assertEquals(2,courseService.getCourseById(courseId,owner).getTotalLessons());
    }

    @Test void categoryCycleAndReferencedDeletionAreRejected() {
        CategoryRequest parentRequest = new CategoryRequest();
        parentRequest.setName("Parent"); parentRequest.setSlug("parent-" + UUID.randomUUID());
        CategoryResponse parent = categoryService.create(parentRequest);
        CategoryRequest childRequest = new CategoryRequest();
        childRequest.setName("Child"); childRequest.setSlug("child-" + UUID.randomUUID()); childRequest.setParentId(parent.id());
        CategoryResponse child = categoryService.create(childRequest);
        parentRequest.setParentId(child.id());
        assertThrows(IllegalArgumentException.class, () -> categoryService.update(parent.id(), parentRequest));
        assertThrows(IllegalStateException.class, () -> categoryService.delete(parent.id()));
    }

    @Test void tagRepositoryDetectsDuplicatesAndCourseReferences() {
        TagRequest request = new TagRequest(); request.setName("Tag " + UUID.randomUUID());
        request.setSlug("tag-" + UUID.randomUUID());
        TagResponse tag = tagService.create(request);
        assertEquals(tag.id(), tagService.update(tag.id(), request).id());
        assertThrows(IllegalStateException.class, () -> tagService.create(request));
        CourseUpdateRequest update = new CourseUpdateRequest(); update.setTagIds(Set.of(tag.id()));
        courseService.updateCourse(courseId, update, owner);
        assertThrows(IllegalStateException.class, () -> tagService.delete(tag.id()));
    }

    @Test void materialAndAnnouncementPersistWithoutExposingEntities() {
        MaterialRequest request = new MaterialRequest(); request.setTitle("Guide");
        request.setBucketName("lumina-videos"); request.setObjectKey("materials/" + courseId + "/guide.pdf"); request.setFileType(MaterialFileType.PDF);
        MaterialResponse material = materialService.create(courseId, request);
        assertNotNull(material.createdAt());
        assertEquals(material.id(), materialService.get(courseId, material.id()).id());
        AnnouncementRequest announcementRequest = new AnnouncementRequest();
        announcementRequest.setTitle("Welcome"); announcementRequest.setContent("Start here");
        AnnouncementResponse announcement = announcementService.create(courseId, announcementRequest);
        assertNotNull(announcement.createdAt());
        assertEquals(owner, announcement.mentorId());
        assertThrows(ResourceNotFoundException.class,
                () -> materialService.update(courseId, UUID.randomUUID(), request));
    }
}
