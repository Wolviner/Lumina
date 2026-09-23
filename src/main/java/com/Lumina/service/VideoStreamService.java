package com.Lumina.service;

import com.Lumina.entity.content.Video;
import com.Lumina.entity.content.Lesson;
import com.Lumina.entity.identity.User;
import com.Lumina.entity.learning.Enrollment;
import com.Lumina.entity.learning.EnrollmentStatus;
import com.Lumina.repository.EnrollmentRepository;
import com.Lumina.repository.LessonRepository;
import com.Lumina.repository.UserRepository;
import com.Lumina.repository.VideoRepository;
import io.minio.GetObjectArgs;
import io.minio.MinioClient;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class VideoStreamService {

    private final MinioClient minioClient;
    private final VideoRepository videoRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final LessonRepository lessonRepository;
    private final UserRepository userRepository;

    @Value("${storage.bucket}")
    private String bucket;

    public byte[] getManifest(UUID videoId, String path, HttpServletRequest request) {
        // 1. Verify enrollment
        assertEnrollment(videoId);

        // 2. Fetch from MinIO
        return fetchFromStorage(path);
    }

    public byte[] getSegment(UUID videoId, String path, HttpServletRequest request) {
        // 1. Verify enrollment
        assertEnrollment(videoId);

        // 2. Optional: Check Referer header to prevent hotlinking
        String referer = request.getHeader("Referer");
        if (referer == null || !referer.contains("localhost:3000")) {
            throw new SecurityException("Invalid referer");
        }

        return fetchFromStorage(path);
    }

    public byte[] getEncryptionKey(UUID videoId, HttpServletRequest request) {
        // Strictest check: Must be enrolled + same session
        assertEnrollment(videoId);

        Video video = videoRepository.findById(videoId)
                .orElseThrow(() -> new RuntimeException("Video not found"));

        if (video.getEncryptionKey() == null) {
            throw new RuntimeException("No encryption key found");
        }

        // Convert hex string back to bytes
        return hexToBytes(video.getEncryptionKey());
    }

    public byte[] getPreviewManifest(UUID videoId, String path) {
        Video video = videoRepository.findById(videoId)
                .orElseThrow(() -> new RuntimeException("Video not found"));

        Lesson lesson = lessonRepository.findByVideoId(videoId)
                .orElseThrow(() -> new RuntimeException("Lesson not found"));

        if (!lesson.getIsFreePreview()) {
            throw new SecurityException("This video is not available for preview");
        }

        return fetchFromStorage(path);
    }

    private void assertEnrollment(UUID videoId) {
        // Get current user from JWT
        String userId = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userRepository.findByEmail(userId).get();
        UUID studentId = user.getId();


        // Find which course this video belongs to
        Lesson lesson = lessonRepository.findByVideoId(videoId)
                .orElseThrow(() -> new RuntimeException("Lesson not found"));

        UUID courseId = lesson.getCourse().getId();

        // Check enrollment
        Enrollment enrollment = enrollmentRepository
                .findByStudentIdAndCourseIdAndStatus(studentId, courseId, EnrollmentStatus.ACTIVE)
                .orElseThrow(() -> new SecurityException("You are not enrolled in this course"));

        if (!enrollment.hasActiveAccess()) {
            throw new SecurityException("Your enrollment has expired");
        }
    }

    private byte[] fetchFromStorage(String objectKey) {
        try (InputStream stream = minioClient.getObject(
                GetObjectArgs.builder()
                        .bucket(bucket)
                        .object(objectKey)
                        .build())) {
            return stream.readAllBytes();
        } catch (Exception e) {
            log.error("Failed to fetch object: {}", objectKey, e);
            throw new RuntimeException("Stream not available", e);
        }
    }

    private static byte[] hexToBytes(String hex) {
        byte[] bytes = new byte[hex.length() / 2];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) Integer.parseInt(hex.substring(2 * i, 2 * i + 2), 16);
        }
        return bytes;
    }

    public byte[] getHlsFile(
            UUID videoId,
            String filePath,
            HttpServletRequest request
    ){

        assertEnrollment(videoId);


        if(filePath.contains("..")){
            throw new SecurityException("Invalid path");
        }


        String objectKey =
                "hls/"
                        + videoId
                        + "/"
                        + filePath;


        byte[] data = fetchFromStorage(objectKey);


        if(filePath.endsWith(".m3u8")){

            String playlist =
                    new String(data, StandardCharsets.UTF_8);


            playlist =
                    rewritePlaylistUrls(
                            videoId,
                            filePath,
                            playlist
                    );


            return playlist.getBytes(StandardCharsets.UTF_8);
        }


        return data;
    }

    private String rewritePlaylistUrls(
            UUID videoId,
            String filePath,
            String playlist
    ) {

        String prefix =
                "/api/v1/videos/"
                        + videoId
                        + "/hls/";


        // Example:
        // filePath = 720p/playlist.m3u8
        // directory = 720p/
        String directory = "";

        int slashIndex = filePath.lastIndexOf("/");

        if (slashIndex != -1) {
            directory = filePath.substring(0, slashIndex + 1);
        }


        StringBuilder result = new StringBuilder();


        for (String line : playlist.split("\n")) {


            // Comments and tags
            if (line.startsWith("#")) {


                // Fix only AES key URI
                if (line.startsWith("#EXT-X-KEY")) {

                    line = line.replaceAll(
                            "URI=\"[^\"]+\"",
                            "URI=\""
                                    + prefix
                                    + "key\""
                    );
                }


                result.append(line);

            }

            // Segment / child playlist URL
            else if (!line.isBlank()) {


                // Already rewritten
                if (line.startsWith("/api/v1/videos")) {

                    result.append(line);

                }
                else {

                    result.append(prefix)
                            .append(directory)
                            .append(line);
                }

            }


            result.append("\n");
        }


        return result.toString();
    }
}