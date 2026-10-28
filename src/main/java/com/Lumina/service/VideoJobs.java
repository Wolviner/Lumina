package com.Lumina.service;

import com.Lumina.dto.video.ProcessingTask;
import com.Lumina.entity.content.*;
import com.Lumina.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
public class VideoJobs {
    private final VideoJobRepository jobs;
    private final VideoRepository videos;

    // Called with the video locked: state and outbox insert commit together.
    @Transactional
    public void enqueue(Video video) {
        if (video.getStatus() == VideoStatus.READY || (video.getStatus() == VideoStatus.PROCESSING && video.getProcessingJobId() != null)) return;
        VideoJob job = new VideoJob();
        job.setVideoId(video.getId());
        jobs.save(job);
        video.setProcessingJobId(job.getId());
        video.setProcessingError(null);
        video.setStatus(VideoStatus.PROCESSING);
    }

    @Transactional
    public void accept(UUID id) {
        jobs.lockById(id).ifPresent(job -> {
            if (job.getState() == VideoJob.State.PENDING) job.setState(VideoJob.State.QUEUED);
        });
    }

    @Transactional
    public boolean recoverLegacyProcessing() {
        // After upgrading/restarting the old in-memory executor, its PROCESSING rows need durable jobs.
        return videos.legacyProcessing().map(video -> { enqueue(video); return true; }).orElse(false);
    }

    @Transactional
    public Optional<ProcessingTask> claim() {
        return jobs.nextWork(Instant.now()).flatMap(job -> {
            var video = videos.findById(job.getVideoId());
            if (video.isEmpty() || !job.getId().equals(video.get().getProcessingJobId())
                    || video.get().getStatus() != VideoStatus.PROCESSING) {
                job.setState(VideoJob.State.FAILED);
                job.setError("Video removed or job superseded");
                return Optional.empty();
            }
            job.setState(VideoJob.State.RUNNING);
            job.setToken(UUID.randomUUID());
            job.setAttempts(job.getAttempts() + 1);
            job.setLeaseUntil(Instant.now().plusSeconds(90));
            Video source = video.get();
            return Optional.of(new ProcessingTask(job.getId(), source.getId(), job.getToken(),
                    job.getAttempts(), source.getBucketName(), source.getObjectKey()));
        });
    }

    @Transactional
    public boolean heartbeat(ProcessingTask task) {
        return jobs.renew(task.jobId(), task.token(), Instant.now().plusSeconds(90)) == 1;
    }
}
