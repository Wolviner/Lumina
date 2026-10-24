package com.Lumina.controller.content;

import com.Lumina.service.content.ContentAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/courses/{courseId}/access")
public class CourseAccessController {
    private final ContentAccessService access;

    @GetMapping
    public AccessResponse get(@PathVariable UUID courseId) {
        var course = access.requireCourse(courseId);
        access.requireVisible(course);
        return new AccessResponse(access.canManage(course), access.canLearn(course));
    }

    public record AccessResponse(boolean canManage, boolean canLearn) {}
}
