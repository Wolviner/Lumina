package com.Lumina.service;

import com.Lumina.entity.content.VideoStatus;
import com.Lumina.repository.VideoRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class VideoProcessingService {
    private final VideoRepository videos;
    private final FFmpegService ffmpeg;

    @Async("taskExecutor")
    public void process(UUID videoId) {
        try {
            var video = videos.findById(videoId).orElseThrow();
            ffmpeg.convertToHls(video);
        } catch (Exception ex) {
            log.error("Video processing failed for {}", videoId, ex);
            videos.findById(videoId).ifPresent(video -> {
                video.setStatus(VideoStatus.FAILED);
                video.setProcessingError("Video conversion failed. Check the source file and retry processing.");
                videos.save(video);
            });
        }
    }
}
