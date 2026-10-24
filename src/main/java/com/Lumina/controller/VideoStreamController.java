package com.Lumina.controller;

import com.Lumina.service.VideoStreamService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/videos")
@RequiredArgsConstructor
public class VideoStreamController {
    private final VideoStreamService streamService;

    @GetMapping("/{videoId}/hls/**")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<byte[]> stream(@PathVariable UUID videoId,HttpServletRequest request) {
        String path=request.getRequestURI().split("/hls/",2)[1];
        return response(path,streamService.getHlsFile(videoId,path,request));
    }
    @GetMapping("/{videoId}/preview/**")
    public ResponseEntity<byte[]> preview(@PathVariable UUID videoId,HttpServletRequest request) {
        String path=request.getRequestURI().split("/preview/",2)[1];
        return response(path,streamService.getPreviewFile(videoId,path));
    }
    // Existing clients may continue using the legacy preview manifest endpoint.
    @GetMapping("/preview/{videoId}/manifest")
    public ResponseEntity<byte[]> legacy(@PathVariable UUID videoId,@RequestParam String path) {
        return response("master.m3u8",streamService.getPreviewManifest(videoId,path));
    }
    private ResponseEntity<byte[]> response(String path,byte[] content) {
        MediaType type=path.endsWith(".m3u8")?MediaType.parseMediaType("application/vnd.apple.mpegurl"):
                path.endsWith(".ts")?MediaType.parseMediaType("video/mp2t"):
                path.endsWith(".mp4")?MediaType.valueOf("video/mp4"):MediaType.APPLICATION_OCTET_STREAM;
        return ResponseEntity.ok().contentType(type).cacheControl(CacheControl.noStore()).body(content);
    }
}
