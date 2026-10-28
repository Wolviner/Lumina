package com.Lumina.service;

import com.Lumina.entity.content.*;
import com.Lumina.dto.video.*;
import com.Lumina.repository.*;
import com.Lumina.repository.content.*;
import com.Lumina.service.content.CoursePublication;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class VideoProcessingFinalizer {
    private final VideoRepository videos;
    private final LessonRepository lessons;
    private final CourseRepository courses;
    private final VideoJobRepository jobs;
    private final VideoVariantRepository variants;
    private final CoursePublication publication;

    @Transactional
    public void complete(ProcessingTask task, ProcessedVideo result) {
        // Lock order is course → video → job everywhere that needs all three.
        videos.courseId(task.videoId()).ifPresent(id -> courses.lockById(id));
        var video = videos.lockById(task.videoId()).orElse(null);
        var job = jobs.lockById(task.jobId()).orElse(null);
        if (!owns(video, job, task)) return; // A reclaimed/stale worker cannot publish its output.
        variants.deleteByVideoId(video.getId());
        variants.flush();
        result.variants().forEach(v -> variants.save(VideoVariant.builder().video(video)
                .quality(v.quality()).objectKey(v.objectKey()).width(v.width()).height(v.height())
                .bandwidth(v.bandwidth()).build()));
        video.setEncryptionKey(result.encryptionKey());
        video.setManifestUrl(result.manifest());
        video.setDurationSeconds(result.duration());
        video.setResolution(result.resolution());
        video.setProcessingError(null);
        video.setStatus(VideoStatus.READY);
        job.setState(VideoJob.State.SUCCEEDED);
        job.setLeaseUntil(null);
        if (video.getLesson() != null) {
            var lesson = video.getLesson();
            lesson.setDurationSeconds(result.duration());
            lessons.flush();
            var course = lesson.getCourse();
            var content = lessons.findByCourseIdOrderByPositionAscIdAsc(course.getId());
            course.setTotalLessons(content.size());
            course.setTotalDurationSeconds(content.stream().mapToInt(item ->
                    item.getDurationSeconds() == null ? 0 : item.getDurationSeconds()).sum());
            publication.tryPublish(course);
        }
    }

    @Transactional
    public void failed(ProcessingTask task, String error, boolean retry) {
        videos.courseId(task.videoId()).ifPresent(id -> courses.lockById(id));
        var video = videos.lockById(task.videoId()).orElse(null);
        var job = jobs.lockById(task.jobId()).orElse(null);
        if (!owns(video, job, task)) return;
        job.setError(error);
        job.setLeaseUntil(null);
        job.setState(retry ? VideoJob.State.QUEUED : VideoJob.State.FAILED);
        job.setAvailableAt(Instant.now().plusSeconds(Math.min(300, 10L * task.attempt())));
        video.setProcessingError(retry ? "Processing will retry automatically." : error);
        if (!retry) video.setStatus(VideoStatus.FAILED);
    }

    private boolean owns(Video video, VideoJob job, ProcessingTask task) {
        return video != null && job != null && job.getState() == VideoJob.State.RUNNING
                && task.jobId().equals(video.getProcessingJobId()) && task.token().equals(job.getToken())
                && job.getLeaseUntil() != null && job.getLeaseUntil().isAfter(Instant.now());
    }
}
