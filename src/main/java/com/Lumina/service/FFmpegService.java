package com.Lumina.service;

import com.Lumina.dto.video.*;
import io.minio.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

@Slf4j
@Service
@RequiredArgsConstructor
public class FFmpegService {
    private final MinioClient minioClient;
    @Value("${media.ffmpeg-path:ffmpeg}") private String ffmpegPath;
    @Value("${media.ffprobe-path:ffprobe}") private String ffprobePath;
    @Value("${media.processing-timeout-seconds:1800}") private long timeoutSeconds;
    @Value("${media.ffmpeg-threads:2}") private int encoderThreads;
    @Value("${media.ffmpeg-preset:fast}") private String preset;
    private record Quality(String name, int width, int height, int bandwidth) {}

    @jakarta.annotation.PostConstruct
    void validateConfiguration() {
        if (encoderThreads < 1 || encoderThreads > 32 || timeoutSeconds < 1)
            throw new IllegalArgumentException("FFmpeg threads must be 1–32 and its timeout must be positive");
    }

    // Synchronous by design: the outer job owns failures and marks FAILED reliably.
    public ProcessedVideo convertToHls(ProcessingTask task, BooleanSupplier ownsLease) {
        Path work = Path.of(System.getProperty("java.io.tmpdir")).toAbsolutePath().normalize();
        Path temp = null;
        try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSeconds);
            temp = Files.createTempDirectory(work, "lumina-hls-" + task.videoId() + "-");
            Path raw = temp.resolve("input");
            minioClient.downloadObject(DownloadObjectArgs.builder().bucket(task.bucket())
                    .object(task.objectKey()).filename(raw.toString()).build());
            Path probe = temp.resolve("probe.txt");
            run(List.of(ffprobePath, "-v", "error", "-select_streams", "v:0", "-show_entries",
                    "stream=width,height:format=duration", "-of", "default=noprint_wrappers=1", raw.toString()), probe, deadline, ownsLease);
            Map<String,String> properties = new HashMap<>();
            for (String line : Files.readAllLines(probe)) {
                String[] pair = line.split("=", 2);
                if (pair.length == 2) properties.put(pair[0], pair[1]);
            }
            int sourceWidth = Integer.parseInt(properties.get("width"));
            int sourceHeight = Integer.parseInt(properties.get("height"));
            int duration = Math.max(1, (int)Math.ceil(Double.parseDouble(properties.get("duration"))));
            List<ProcessedVideo.Variant> variants = new ArrayList<>();
            List<Quality> qualities = new ArrayList<>();
            for (Quality q : List.of(new Quality("1080p",1920,1080,5000000),
                    new Quality("720p",1280,720,2500000),new Quality("480p",854,480,1000000))) {
                if (sourceHeight >= q.height()) qualities.add(q);
            }
            if (qualities.isEmpty()) qualities.add(new Quality("source",
                    Math.max(2,sourceWidth/2*2),Math.max(2,sourceHeight/2*2),800000));
            byte[] key = new byte[16]; new java.security.SecureRandom().nextBytes(key);
            Files.write(temp.resolve("enc.key"), key);
            Files.writeString(temp.resolve("key_info"), "/api/v1/videos/" + task.videoId()
                    + "/hls/key\n" + temp.resolve("enc.key").toAbsolutePath() + "\n");
            // Decode the source once; scale and encode all renditions in one FFmpeg pipeline.
            List<String> command = new ArrayList<>(List.of(ffmpegPath,"-hide_banner","-loglevel","error","-y",
                    "-threads",String.valueOf(encoderThreads),"-i",raw.toString(),"-filter_complex_threads",String.valueOf(encoderThreads)));
            StringBuilder filters = new StringBuilder();
            if (qualities.size() > 1) {
                filters.append("[0:v]split=").append(qualities.size());
                for (int i=0;i<qualities.size();i++) filters.append("[in").append(i).append(']');
                filters.append(';');
            }
            for (int i=0;i<qualities.size();i++) {
                Quality q=qualities.get(i);
                if (i>0) filters.append(';');
                filters.append(qualities.size()>1 ? "[in"+i+"]" : "[0:v]")
                        .append("scale=").append(q.width()).append(':').append(q.height())
                        .append(":force_original_aspect_ratio=decrease:force_divisible_by=2,pad=")
                        .append(q.width()).append(':').append(q.height()).append(":(ow-iw)/2:(oh-ih)/2[out").append(i).append(']');
            }
            command.addAll(List.of("-filter_complex",filters.toString()));
            for (int i=0;i<qualities.size();i++) {
                Quality q=qualities.get(i);
                Path dir=Files.createDirectories(temp.resolve(q.name()));
                command.addAll(List.of("-map","[out"+i+"]","-map","0:a:0?","-c:v","libx264",
                        "-threads",String.valueOf(encoderThreads),"-preset",preset,"-crf","23","-pix_fmt","yuv420p",
                        "-b:v",String.valueOf(q.bandwidth()),"-c:a","aac","-b:a","128k",
                        "-force_key_frames","expr:gte(t,n_forced*6)","-sc_threshold","0",
                        "-hls_time","6","-hls_key_info_file",temp.resolve("key_info").toString(),
                        "-hls_playlist_type","vod","-hls_flags","independent_segments","-f","hls",dir.resolve("playlist.m3u8").toString()));
            }
            run(command,temp.resolve("encode.log"),deadline,ownsLease);
            StringBuilder master = new StringBuilder("#EXTM3U\n#EXT-X-VERSION:3\n");
            for (Quality q : qualities) {
                check(deadline, ownsLease);
                Path dir=temp.resolve(q.name());
                String prefix = task.outputPrefix() + q.name() + "/";
                try (var children = Files.list(dir)) {
                    for (Path file : children.toList()) {
                        check(deadline, ownsLease);
                        upload(task.bucket(), file, prefix + file.getFileName(),
                            file.toString().endsWith(".m3u8") ? "application/vnd.apple.mpegurl" : "video/mp2t");
                    }
                }
                variants.add(new ProcessedVideo.Variant(q.name(),q.width(),q.height(),q.bandwidth(),prefix+"playlist.m3u8"));
                master.append("#EXT-X-STREAM-INF:BANDWIDTH=").append(q.bandwidth()).append(",RESOLUTION=")
                        .append(q.width()).append('x').append(q.height()).append('\n').append(q.name()).append("/playlist.m3u8\n");
            }
            Path manifest = temp.resolve("master.m3u8");
            Files.writeString(manifest, master, StandardCharsets.UTF_8);
            check(deadline, ownsLease);
            String manifestKey = task.outputPrefix()+"master.m3u8";
            upload(task.bucket(), manifest, manifestKey,"application/vnd.apple.mpegurl");
            return new ProcessedVideo(HexFormat.of().formatHex(key), duration, sourceWidth+"x"+sourceHeight, manifestKey, List.copyOf(variants));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt(); throw new IllegalStateException("Video processing was interrupted", ex);
        } catch (Exception ex) {
            throw new IllegalStateException("Video processing failed", ex);
        } finally {
            if (temp != null && temp.getParent().equals(work) && temp.getFileName().toString().startsWith("lumina-hls-")) {
                try (var files = Files.walk(temp)) {
                    for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(file);
                } catch (Exception ex) { log.warn("Unable to remove processing directory {}", temp); }
            }
        }
    }

    private void run(List<String> command, Path output, long deadline, BooleanSupplier ownsLease) throws Exception {
        Process process = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(output.toFile()).start();
        try {
            while (!process.waitFor(1, TimeUnit.SECONDS)) check(deadline, ownsLease);
            check(deadline, ownsLease);
        } catch (Exception ex) {
            process.destroyForcibly(); throw ex;
        }
        if (process.exitValue() != 0) throw new IllegalArgumentException("The media file could not be decoded.");
    }

    private void check(long deadline, BooleanSupplier ownsLease) throws InterruptedException {
        if (Thread.currentThread().isInterrupted()) throw new InterruptedException("Worker interrupted");
        if (!ownsLease.getAsBoolean()) throw new IllegalStateException("Worker lease lost");
        if (System.nanoTime() > deadline) throw new IllegalStateException("Video processing timed out");
    }

    private void upload(String bucket, Path file, String key, String type) throws Exception {
        try (InputStream stream = Files.newInputStream(file)) {
            minioClient.putObject(PutObjectArgs.builder().bucket(bucket).object(key)
                    .stream(stream,Files.size(file),-1).contentType(type).build());
        }
    }
}
