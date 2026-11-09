package com.Lumina.controller;

import com.Lumina.dto.apiResponse.ApiResponse;
import com.Lumina.dto.video.InitUploadRequest;
import com.Lumina.dto.video.UploadUrlResponse;
import com.Lumina.service.VideoUploadService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/videos")
@RequiredArgsConstructor
public class VideoController {

    private final VideoUploadService videoUploadService;

    @PostMapping("/multipart/init")
    @PreAuthorize("hasAnyRole('MENTOR','ADMIN')")
    public com.Lumina.dto.video.MultipartUploadResponse initMultipart(@Valid @RequestBody InitUploadRequest request) {
        return videoUploadService.initMultipart(request.getFileName(), request.getContentType(), request.getFileSize(), request.getLessonId());
    }

    @GetMapping("/{videoId}/multipart")
    @PreAuthorize("hasAnyRole('MENTOR','ADMIN')")
    public com.Lumina.dto.video.MultipartUploadResponse multipartStatus(@PathVariable UUID videoId) {
        return videoUploadService.multipartStatus(videoId);
    }

    @PostMapping("/{videoId}/multipart/parts/{number}")
    @PreAuthorize("hasAnyRole('MENTOR','ADMIN')")
    public java.util.Map<String,String> partUrl(@PathVariable UUID videoId, @PathVariable int number) {
        return java.util.Map.of("url", videoUploadService.partUrl(videoId, number));
    }

    @PostMapping("/{videoId}/multipart/complete")
    @PreAuthorize("hasAnyRole('MENTOR','ADMIN')")
    public ResponseEntity<Void> completeMultipart(@PathVariable UUID videoId) {
        videoUploadService.completeMultipart(videoId);
        return ResponseEntity.accepted().build();
    }

    /**
     * Step 1: Mentor requests upload URL
     * Frontend gets a presigned URL and uploads directly to MinIO
     */
    @PostMapping("/init-upload")
    @PreAuthorize("hasAnyRole('MENTOR','ADMIN')")
    public ResponseEntity<ApiResponse<UploadUrlResponse>> initUpload(
            @Valid @RequestBody InitUploadRequest request) {

        UploadUrlResponse response = videoUploadService.generatePresignedUploadUrl(
                request.getFileName(),
                request.getContentType(),
                request.getFileSize(), request.getLessonId()
        );

        return ResponseEntity.ok(ApiResponse.success(response));
    }

    /**
     * Step 2: Frontend notifies backend that upload is complete
     * Backend triggers FFmpeg HLS conversion asynchronously
     */
    @PostMapping("/{videoId}/confirm-upload")
    @PreAuthorize("hasAnyRole('MENTOR','ADMIN')")
    public ResponseEntity<ApiResponse<Void>> confirmUpload(
            @PathVariable UUID videoId,
            @RequestParam(required = false) String objectKey) {

        videoUploadService.processUploadedVideo(videoId, objectKey);
        return ResponseEntity.ok(ApiResponse.success(null, "Video queued for processing"));
    }

    @PutMapping("/{videoId}/content")
    @PreAuthorize("hasAnyRole('MENTOR','ADMIN')")
    public ResponseEntity<Void> uploadContent(@PathVariable UUID videoId,
            jakarta.servlet.http.HttpServletRequest request) throws java.io.IOException {
        videoUploadService.uploadContent(videoId, request.getInputStream(),
                request.getContentLengthLong(), request.getContentType());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{videoId}")
    @PreAuthorize("hasAnyRole('MENTOR','ADMIN')")
    public com.Lumina.dto.video.VideoStatusResponse status(@PathVariable UUID videoId) {
        return videoUploadService.status(videoId);
    }

    @DeleteMapping("/{videoId}")
    @PreAuthorize("hasAnyRole('MENTOR','ADMIN')")
    public ResponseEntity<Void> remove(@PathVariable UUID videoId) {
        videoUploadService.remove(videoId);
        return ResponseEntity.noContent().build();
    }
}
