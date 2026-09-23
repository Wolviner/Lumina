package com.Lumina.controller;

import com.Lumina.entity.content.Video;
import com.Lumina.service.VideoStreamService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Slf4j
@RestController
@RequestMapping("/api/v1/videos")
@RequiredArgsConstructor
public class VideoStreamController {

    private final VideoStreamService streamService;

    /**
     * Serves the master.m3u8 or playlist.m3u8 manifest
     * Checks enrollment before serving
     */
//    @GetMapping("/stream/{videoId}/manifest")
//    @PreAuthorize("isAuthenticated()")
//    public ResponseEntity<byte[]> getManifest(
//            @PathVariable UUID videoId,
//            @RequestParam String path, // hls/{id}/master.m3u8
//            HttpServletRequest request) {
//
//        // Security: Verify user is enrolled in the course containing this video
//        byte[] manifest = streamService.getManifest(videoId, path, request);
//
//        HttpHeaders headers = new HttpHeaders();
//        headers.setContentType(MediaType.parseMediaType("application/vnd.apple.mpegurl"));
//        headers.setCacheControl(CacheControl.noStore());
//
//        return ResponseEntity.ok()
//                .headers(headers)
//                .body(manifest);
//    }

    /**
     * Serves individual .ts segments
     * Also protected by enrollment check
     */
//    @GetMapping("/stream/{videoId}/segment")
//    @PreAuthorize("isAuthenticated()")
//    public ResponseEntity<byte[]> getSegment(
//            @PathVariable UUID videoId,
//            @RequestParam String path, // hls/{id}/1080p/segment0.ts
//            HttpServletRequest request) {
//
//        byte[] segment = streamService.getSegment(videoId, path, request);
//
//        HttpHeaders headers = new HttpHeaders();
//        headers.setContentType(MediaType.parseMediaType("video/mp2t"));
//        headers.setCacheControl(CacheControl.maxAge(60, java.util.concurrent.TimeUnit.SECONDS));
//
//        return ResponseEntity.ok()
//                .headers(headers)
//                .body(segment);
//    }

    /**
     * Serves the AES-128 decryption key
     * This is the most protected endpoint. Only enrolled users get the key.
     */
//    @GetMapping("/key")
//    @PreAuthorize("isAuthenticated()")
//    public ResponseEntity<byte[]> getEncryptionKey(
//            @RequestParam UUID videoId,
//            HttpServletRequest request) {
//
//        byte[] key = streamService.getEncryptionKey(videoId, request);
//        System.out.println("KEY ===="+key);
//        System.out.println("KEY LENGTH===="+key.length);
//        HttpHeaders headers = new HttpHeaders();
//        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
//        headers.setCacheControl(CacheControl.noStore());
//        // Prevent browser from caching the key
//        headers.setPragma("no-cache");
//
//        return ResponseEntity.ok()
//                .headers(headers)
//                .body(key);
//    }

    @GetMapping("/{videoId}/hls/**")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<byte[]> streamHls(
            @PathVariable UUID videoId,
            HttpServletRequest request
    ) {
        String filePath =
                request.getRequestURI()
                        .split("/hls/",2)[1];
        byte[] content =
                streamService.getHlsFile(videoId, filePath, request);


        HttpHeaders headers = new HttpHeaders();

        if (filePath.endsWith(".m3u8")) {

            headers.setContentType(
                    MediaType.parseMediaType(
                            "application/vnd.apple.mpegurl"
                    )
            );

            headers.setCacheControl(CacheControl.noStore());

        }
        else if (filePath.endsWith(".ts")) {

            headers.setContentType(
                    MediaType.valueOf("video/mp2t")
            );

            headers.setCacheControl(
                    CacheControl.maxAge(
                            1,
                            TimeUnit.HOURS
                    )
            );
        }


        return ResponseEntity.ok()
                .headers(headers)
                .body(content);
    }



    @GetMapping("/{videoId}/hls/key")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<byte[]> getKey(
            @PathVariable UUID videoId,
            HttpServletRequest request
    ){

        byte[] key =
                streamService.getEncryptionKey(videoId, request);


        HttpHeaders headers = new HttpHeaders();

        headers.setContentType(
                MediaType.APPLICATION_OCTET_STREAM
        );

        headers.setCacheControl(CacheControl.noStore());


        return ResponseEntity.ok()
                .headers(headers)
                .body(key);
    }

    /**
     * Preview videos (free lessons) - no enrollment check, but rate limited
     */
    @GetMapping("/preview/{videoId}/manifest")
    public ResponseEntity<byte[]> getPreviewManifest(
            @PathVariable UUID videoId,
            @RequestParam String path) {

        byte[] manifest = streamService.getPreviewManifest(videoId, path);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType("application/vnd.apple.mpegurl"));

        return ResponseEntity.ok()
                .headers(headers)
                .body(manifest);
    }
}
