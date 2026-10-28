package com.Lumina.service;

import com.Lumina.dto.video.*;
import com.Lumina.entity.content.*;
import com.Lumina.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(properties = {"media.pipeline.enabled=true", "media.worker.enabled=true", "media.worker.poll-ms=100", "media.outbox.poll-ms=100"})
@EmbeddedKafka(partitions=1, topics="video.processing.requested", bootstrapServersProperty="spring.kafka.bootstrap-servers")
@org.springframework.test.annotation.DirtiesContext(classMode = org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
class VideoKafkaIntegrationTest {
    @Autowired VideoJobs jobs;
    @Autowired VideoRepository videos;
    @Autowired VideoJobRepository jobRows;
    @Autowired TransactionTemplate transactions;
    @Autowired KafkaTemplate<String,String> kafka;
    @MockitoBean FFmpegService ffmpeg;

    @Test void outboxKafkaInboxAndExecutorCompleteJobOnceDespiteDuplicateDelivery() throws Exception {
        when(ffmpeg.convertToHls(any(),any())).thenAnswer(call -> {
            ProcessingTask task=call.getArgument(0);
            return new ProcessedVideo("00112233445566778899aabbccddeeff",7,"320x180",task.outputPrefix()+"master.m3u8",List.of());
        });
        UUID videoId=transactions.execute(tx -> {
            var video=videos.saveAndFlush(Video.builder().bucketName("test").objectKey("raw/test").build());
            jobs.enqueue(video); return video.getId();
        });
        UUID id=videos.findById(videoId).orElseThrow().getProcessingJobId();
        // The producer may also deliver the durable outbox record: all deliveries refer to the same job.
        kafka.send("video.processing.requested",videoId.toString(),id.toString()).get(10,TimeUnit.SECONDS);
        kafka.send("video.processing.requested",videoId.toString(),id.toString()).get(10,TimeUnit.SECONDS);
        long deadline=System.nanoTime()+Duration.ofSeconds(30).toNanos();
        while(videos.findById(videoId).orElseThrow().getStatus()!=VideoStatus.READY && System.nanoTime()<deadline) Thread.sleep(100);
        assertEquals(VideoStatus.READY,videos.findById(videoId).orElseThrow().getStatus());
        assertEquals(VideoJob.State.SUCCEEDED,jobRows.findById(id).orElseThrow().getState());
        verify(ffmpeg,times(1)).convertToHls(argThat(task -> task.videoId().equals(videoId)),any());
    }
}
