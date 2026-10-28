package com.Lumina.service;

import com.Lumina.dto.video.ProcessingTask;
import io.minio.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class FFmpegServiceTest {
    @TempDir Path temp;
    @Test void realEncoderProducesMultipleEncryptedRenditionsFromOnePipeline() throws Exception {
        Process available;
        try { available=new ProcessBuilder("ffmpeg","-version").redirectOutput(ProcessBuilder.Redirect.DISCARD).start(); }
        catch(java.io.IOException missing) { Assumptions.assumeTrue(false,"FFmpeg is not installed");return; }
        Assumptions.assumeTrue(available.waitFor(10,TimeUnit.SECONDS) && available.exitValue()==0,"FFmpeg unavailable");
        Path source=temp.resolve("fixture.mp4");
        var generate=new ProcessBuilder("ffmpeg","-v","error","-f","lavfi","-i","testsrc2=size=1280x720:rate=24",
                "-t","1","-c:v","libx264","-threads","2","-preset","ultrafast","-y",source.toString()).redirectError(ProcessBuilder.Redirect.INHERIT).start();
        assertTrue(generate.waitFor(20,TimeUnit.SECONDS));assertEquals(0,generate.exitValue());
        var storage=mock(MinioClient.class); var encoded=new HashMap<String,byte[]>();
        doAnswer(call -> { DownloadObjectArgs args=call.getArgument(0);Files.copy(source,Path.of(args.filename()));return null; })
                .when(storage).downloadObject(any(DownloadObjectArgs.class));
        when(storage.putObject(any(PutObjectArgs.class))).thenAnswer(call -> {
            PutObjectArgs args=call.getArgument(0); encoded.put(args.object(),args.stream().readAllBytes()); return null;
        });
        var service=new FFmpegService(storage);
        ReflectionTestUtils.setField(service,"ffmpegPath","ffmpeg");ReflectionTestUtils.setField(service,"ffprobePath","ffprobe");
        ReflectionTestUtils.setField(service,"timeoutSeconds",60L);ReflectionTestUtils.setField(service,"encoderThreads",2);
        ReflectionTestUtils.setField(service,"preset","ultrafast");
        var task=new ProcessingTask(UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID(),1,"test","raw");
        var result=service.convertToHls(task,()->true);
        assertEquals(2,result.variants().size());
        assertTrue(new String(encoded.get(result.manifest()),java.nio.charset.StandardCharsets.UTF_8).startsWith("#EXTM3U\n"));
        for(var variant:result.variants()) {
            String playlist=new String(encoded.get(variant.objectKey()),java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(playlist.contains("#EXT-X-KEY:METHOD=AES-128"));assertTrue(playlist.contains("#EXT-X-ENDLIST"));
        }
        assertTrue(encoded.keySet().stream().allMatch(key -> key.startsWith(task.outputPrefix())));
        assertTrue(encoded.keySet().stream().anyMatch(key -> key.endsWith(".ts")));
    }
}
