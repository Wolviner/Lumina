package com.Lumina.service;

import com.Lumina.entity.content.*;
import com.Lumina.repository.VideoRepository;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VideoProcessingServiceTest {
    @Test void conversionFailureProducesRetryableFailedStatus() {
        VideoRepository videos=mock(VideoRepository.class);FFmpegService ffmpeg=mock(FFmpegService.class);
        Video video=Video.builder().id(UUID.randomUUID()).status(VideoStatus.PROCESSING).build();
        when(videos.findById(video.getId())).thenReturn(Optional.of(video));
        doThrow(new IllegalStateException("Decoder rejected file")).when(ffmpeg).convertToHls(video);
        new VideoProcessingService(videos,ffmpeg).process(video.getId());
        assertEquals(VideoStatus.FAILED,video.getStatus());assertNotNull(video.getProcessingError());verify(videos).save(video);
    }
}
