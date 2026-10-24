package com.Lumina.controller.content;

import com.Lumina.repository.content.CourseRepository;
import com.Lumina.repository.content.CourseMaterialRepository;
import com.Lumina.util.SecurityUtils;
import com.Lumina.entity.content.CourseStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;

@RestController
@RequiredArgsConstructor
public class MentorOverviewController {
    private final CourseRepository courses;
    private final CourseMaterialRepository materials;

    @GetMapping("/api/v1/courses/mentor/overview")
    @PreAuthorize("hasRole('MENTOR')")
    @Transactional(readOnly=true)
    public Overview overview() {
        var id=SecurityUtils.getCurrentUserId();
        return new Overview(courses.countByMentorId(id),courses.countByMentorIdAndStatus(id,CourseStatus.PUBLISHED),
                courses.totalMentorLessons(id),materials.countMentorMaterials(id));
    }
    public record Overview(long courses,long published,long lessons,long materials) {}
}
