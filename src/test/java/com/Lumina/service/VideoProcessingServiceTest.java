package com.Lumina.service;

import com.Lumina.dto.video.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VideoProcessingServiceTest {
    @Test void conversionFailureProducesRetryableFailedStatus() {
        var jobs=mock(VideoJobs.class); var ffmpeg=mock(FFmpegService.class);
        var finalizer=mock(VideoProcessingFinalizer.class);
        var heartbeats=Executors.newSingleThreadScheduledExecutor();
        var task=new ProcessingTask(UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID(),1,"bucket","key");
        when(ffmpeg.convertToHls(eq(task),any())).thenThrow(new IllegalStateException("Decoder rejected file"));
        try {
            new VideoProcessingService(jobs,ffmpeg,finalizer,mock(ThreadPoolTaskExecutor.class),heartbeats,3).process(task);
            verify(finalizer).failed(eq(task),anyString(),eq(true));
            verify(finalizer,never()).complete(any(),any());
        } finally { heartbeats.shutdownNow(); }
    }
}
