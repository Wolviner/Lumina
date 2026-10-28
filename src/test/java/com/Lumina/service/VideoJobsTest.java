package com.Lumina.service;

import com.Lumina.entity.content.*;
import com.Lumina.repository.*;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VideoJobsTest {
    @Test void duplicateKafkaDeliveryCannotRestartRunningOrCompletedJob() {
        var jobs=mock(VideoJobRepository.class); var videos=mock(VideoRepository.class);
        var service=new VideoJobs(jobs,videos); var job=new VideoJob();
        when(jobs.lockById(job.getId())).thenReturn(Optional.of(job));
        service.accept(job.getId()); assertEquals(VideoJob.State.QUEUED,job.getState());
        job.setState(VideoJob.State.RUNNING); service.accept(job.getId());
        assertEquals(VideoJob.State.RUNNING,job.getState());
        job.setState(VideoJob.State.SUCCEEDED); service.accept(job.getId());
        assertEquals(VideoJob.State.SUCCEEDED,job.getState());
    }
    @Test void enqueueIsIdempotentWhileVideoLocked() {
        var jobs=mock(VideoJobRepository.class); var service=new VideoJobs(jobs,mock(VideoRepository.class));
        var video=Video.builder().id(UUID.randomUUID()).build();
        service.enqueue(video); UUID jobId=video.getProcessingJobId(); service.enqueue(video);
        verify(jobs,times(1)).save(any()); assertEquals(jobId,video.getProcessingJobId());
        assertEquals(VideoStatus.PROCESSING,video.getStatus());
    }
    @Test void reclaimedJobReceivesNewFencingToken() {
        var jobs=mock(VideoJobRepository.class); var videos=mock(VideoRepository.class);
        var job=new VideoJob(); job.setVideoId(UUID.randomUUID());job.setToken(UUID.randomUUID());
        UUID oldToken=job.getToken();job.setLeaseUntil(Instant.now().minusSeconds(1));job.setState(VideoJob.State.RUNNING);
        var video=Video.builder().id(job.getVideoId()).processingJobId(job.getId()).status(VideoStatus.PROCESSING).bucketName("b").objectKey("k").build();
        when(jobs.nextWork(any())).thenReturn(Optional.of(job));when(videos.findById(video.getId())).thenReturn(Optional.of(video));
        var task=new VideoJobs(jobs,videos).claim().orElseThrow();
        assertNotEquals(oldToken,task.token());assertEquals(1,task.attempt());assertTrue(job.getLeaseUntil().isAfter(Instant.now()));
    }
}
