package com.Lumina.service;

import com.Lumina.dto.video.ProcessingTask;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
@Service
@ConditionalOnProperty(name = {"media.pipeline.enabled", "media.worker.enabled"}, havingValue = "true", matchIfMissing = true)
public class VideoProcessingService {
    private final VideoJobs jobs;
    private final FFmpegService ffmpeg;
    private final VideoProcessingFinalizer finalizer;
    private final ThreadPoolTaskExecutor executor;
    private final ScheduledExecutorService heartbeats;
    private final int maxAttempts;

    public VideoProcessingService(VideoJobs jobs, FFmpegService ffmpeg, VideoProcessingFinalizer finalizer,
            @Qualifier("videoExecutor") ThreadPoolTaskExecutor executor, ScheduledExecutorService heartbeats,
            @Value("${media.worker.max-attempts:3}") int maxAttempts) {
        this.jobs = jobs; this.ffmpeg = ffmpeg; this.finalizer = finalizer;
        this.executor = executor; this.heartbeats = heartbeats; this.maxAttempts = maxAttempts;
    }

    @Scheduled(fixedDelayString = "${media.worker.poll-ms:1000}")
    public void dispatch() {
        for (int i = 0; i < executor.getCorePoolSize(); i++) {
            try { executor.execute(() -> jobs.claim().ifPresent(this::process)); }
            catch (org.springframework.core.task.TaskRejectedException full) { break; }
        }
    }

    void process(ProcessingTask task) {
        if (task.attempt() > maxAttempts) {
            finalizer.failed(task, "Processing interrupted too many times", false);
            return;
        }
        AtomicBoolean ownsLease = new AtomicBoolean(true);
        ScheduledFuture<?> renewal = heartbeats.scheduleAtFixedRate(() -> {
            try { if (!jobs.heartbeat(task)) ownsLease.set(false); }
            catch (Exception ex) { ownsLease.set(false); log.warn("Lease renewal failed for {}", task.jobId(), ex); }
        }, 20, 20, TimeUnit.SECONDS);
        try {
            var result = ffmpeg.convertToHls(task, ownsLease::get);
            finalizer.complete(task, result);
        } catch (Exception ex) {
            log.error("Processing attempt {} failed for video {}", task.attempt(), task.videoId(), ex);
            finalizer.failed(task, "Video conversion failed. Check the source file or retry processing.", task.attempt() < maxAttempts);
        } finally { renewal.cancel(false); }
    }
}
