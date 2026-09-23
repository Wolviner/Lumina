package com.Lumina.service;

import com.Lumina.dto.video.UploadUrlResponse;
import com.Lumina.entity.content.Video;
import com.Lumina.entity.content.VideoStatus;
import com.Lumina.repository.LessonRepository;
import com.Lumina.repository.VideoRepository;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MinioClient;
import io.minio.http.Method;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class VideoUploadService {

    private final MinioClient minioClient;
    private final VideoRepository videoRepository;
    private final LessonRepository lessonRepository;
    private final FFmpegService ffmpegService;

    @Value("${storage.bucket}")
    private String bucket;

    @Value("${storage.upload-url-expiry}")
    private int uploadExpiry;

    public UploadUrlResponse generatePresignedUploadUrl(String fileName, String contentType, long fileSize) {
        try {
            // Validate file type
            if (!isValidVideoType(contentType)) {
                throw new IllegalArgumentException("Invalid file type. Only MP4, MOV, MKV allowed.");
            }

            // Validate size (max 2GB)
            if (fileSize > 2L * 1024 * 1024 * 1024) {
                throw new IllegalArgumentException("File too large. Max 2GB.");
            }

            // Create DB record first
            Video video = Video.builder()
//                    .id(UUID.randomUUID())
                    .originalFilename(fileName)
                    .contentType(contentType)
                    .fileSizeBytes(fileSize)
                    .status(VideoStatus.UPLOADING)
                    .storageProvider("MINIO")
                    .bucketName(bucket)

                    .build();

            videoRepository.save(video);

            // Generate unique object key: raw/{videoId}/{filename}
            String objectKey = String.format("raw/%s/%s", video.getId(), sanitizeFileName(fileName));
            video.setObjectKey(objectKey);
            videoRepository.save(video);

            Map<String, String> headers = Map.of(
                    "Content-Type", contentType
            );
            // Generate presigned PUT URL (5 minutes)
            String presignedUrl = minioClient.getPresignedObjectUrl(
                    GetPresignedObjectUrlArgs.builder()
                            .method(Method.PUT)
                            .bucket(bucket)
                            .object(objectKey)
                            .expiry(uploadExpiry, TimeUnit.SECONDS)
                            .extraHeaders(headers)
                            .build()
            );

            return new UploadUrlResponse(video.getId(), presignedUrl, objectKey);

        } catch (Exception e) {
            log.error("Failed to generate presigned URL", e);
            throw new RuntimeException("Upload initialization failed", e);
        }
    }

    @Async("taskExecutor")
    public void processUploadedVideo(UUID videoId, String objectKey) {
        try {
            Video video = videoRepository.findById(videoId)
                    .orElseThrow(() -> new RuntimeException("Video not found"));

            // Verify object exists in MinIO
            // ... validation logic ...

            video.setStatus(VideoStatus.PROCESSING);
            videoRepository.save(video);

            // Trigger FFmpeg HLS conversion
            ffmpegService.convertToHls(video);

        } catch (Exception e) {
            log.error("Video processing failed for {}", videoId, e);
            Video video = videoRepository.findById(videoId).orElseThrow();
            video.setStatus(VideoStatus.FAILED);
            videoRepository.save(video);
        }
    }

    private boolean isValidVideoType(String contentType) {
        return contentType != null && (
                contentType.equals("video/mp4") ||
                        contentType.equals("video/quicktime") ||
                        contentType.equals( "video/x-matroska")
        );
    }

    private String sanitizeFileName(String fileName) {
        return fileName.replaceAll("[^a-zA-Z0-9.-]", "_");
    }
}