package com.Lumina.controller.content;

import com.Lumina.dto.content.MaterialResponse;
import com.Lumina.entity.content.AccessType;
import com.Lumina.service.content.MaterialUploadService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/courses/{courseId}/materials")
public class MaterialUploadController {
    private final MaterialUploadService uploads;

    @PostMapping(value="/upload",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('MENTOR')")
    @ResponseStatus(HttpStatus.CREATED)
    public MaterialResponse upload(@PathVariable UUID courseId,@RequestParam MultipartFile file,
            @RequestParam String title,@RequestParam(required=false) String description,
            @RequestParam(required=false) UUID lessonId,
            @RequestParam(defaultValue="ENROLLED") AccessType accessType,
            @RequestParam(defaultValue="true") boolean isDownloadable) {
        return uploads.upload(courseId,file,title,description,lessonId,accessType,isDownloadable);
    }
}
