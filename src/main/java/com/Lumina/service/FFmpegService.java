package com.Lumina.service;

import com.Lumina.entity.content.Video;
import com.Lumina.entity.content.VideoVariant;
import com.Lumina.repository.VideoVariantRepository;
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

@Slf4j
@Service
@RequiredArgsConstructor
public class FFmpegService {
    private final MinioClient minioClient;
    private final VideoVariantRepository variants;
    private final VideoProcessingFinalizer finalizer;
    @Value("${media.ffmpeg-path:ffmpeg}") private String ffmpegPath;
    @Value("${media.ffprobe-path:ffprobe}") private String ffprobePath;
    @Value("${media.processing-timeout-seconds:1800}") private long timeoutSeconds;
    private record Quality(String name, int width, int height, int bandwidth) {}

    // Synchronous by design: the outer job owns failures and marks FAILED reliably.
    public void convertToHls(Video video) {
        Path work = Path.of(System.getProperty("java.io.tmpdir")).toAbsolutePath().normalize();
        Path temp = null;
        try {
            temp = Files.createTempDirectory(work, "lumina-hls-" + video.getId() + "-");
            Path raw = temp.resolve("input");
            minioClient.downloadObject(DownloadObjectArgs.builder().bucket(video.getBucketName())
                    .object(video.getObjectKey()).filename(raw.toString()).build());
            Path probe = temp.resolve("probe.txt");
            run(List.of(ffprobePath, "-v", "error", "-select_streams", "v:0", "-show_entries",
                    "stream=width,height:format=duration", "-of", "default=noprint_wrappers=1", raw.toString()), probe);
            Map<String,String> properties = new HashMap<>();
            for (String line : Files.readAllLines(probe)) {
                String[] pair = line.split("=", 2);
                if (pair.length == 2) properties.put(pair[0], pair[1]);
            }
            int sourceWidth = Integer.parseInt(properties.get("width"));
            int sourceHeight = Integer.parseInt(properties.get("height"));
            int duration = Math.max(1, (int)Math.ceil(Double.parseDouble(properties.get("duration"))));
            variants.deleteByVideoId(video.getId());
            List<Quality> qualities = new ArrayList<>();
            for (Quality q : List.of(new Quality("1080p",1920,1080,5000000),
                    new Quality("720p",1280,720,2500000),new Quality("480p",854,480,1000000))) {
                if (sourceHeight >= q.height()) qualities.add(q);
            }
            if (qualities.isEmpty()) qualities.add(new Quality("source",
                    Math.max(2,sourceWidth/2*2),Math.max(2,sourceHeight/2*2),800000));
            byte[] key = new byte[16]; new java.security.SecureRandom().nextBytes(key);
            Files.write(temp.resolve("enc.key"), key);
            Files.writeString(temp.resolve("key_info"), "/api/v1/videos/" + video.getId()
                    + "/hls/key\n" + temp.resolve("enc.key").toAbsolutePath() + "\n");
            StringBuilder master = new StringBuilder("#EXTM3U\n#EXT-X-VERSION:3\n");
            for (Quality q : qualities) {
                Path dir = Files.createDirectories(temp.resolve(q.name()));
                run(List.of(ffmpegPath,"-hide_banner","-loglevel","error","-y","-i",raw.toString(),
                        "-map","0:v:0","-map","0:a:0?","-c:v","libx264","-threads","2","-filter_threads","2",
                        "-preset","fast","-crf","23","-vf","scale=" + q.width() + ":" + q.height()
                        + ":force_original_aspect_ratio=decrease:force_divisible_by=2,pad=" + q.width() + ":" + q.height()
                        + ":(ow-iw)/2:(oh-ih)/2","-pix_fmt","yuv420p","-b:v",String.valueOf(q.bandwidth()),
                        "-c:a","aac","-b:a","128k","-hls_time","6","-hls_key_info_file",temp.resolve("key_info").toString(),
                        "-hls_playlist_type","vod","-f","hls",dir.resolve("playlist.m3u8").toString()),temp.resolve(q.name()+".log"));
                String prefix = "hls/" + video.getId() + "/" + q.name() + "/";
                try (var children = Files.list(dir)) {
                    for (Path file : children.toList()) upload(video.getBucketName(), file, prefix + file.getFileName(),
                            file.toString().endsWith(".m3u8") ? "application/vnd.apple.mpegurl" : "video/mp2t");
                }
                variants.save(VideoVariant.builder().video(video).quality(q.name()).objectKey(prefix+"playlist.m3u8")
                        .width(q.width()).height(q.height()).bandwidth(q.bandwidth()).build());
                master.append("#EXT-X-STREAM-INF:BANDWIDTH=").append(q.bandwidth()).append(",RESOLUTION=")
                        .append(q.width()).append('x').append(q.height()).append('\n').append(q.name()).append("/playlist.m3u8\n");
            }
            Path manifest = temp.resolve("master.m3u8");
            Files.writeString(manifest, master, StandardCharsets.UTF_8);
            upload(video.getBucketName(), manifest, "hls/"+video.getId()+"/master.m3u8","application/vnd.apple.mpegurl");
            finalizer.complete(video.getId(), HexFormat.of().formatHex(key), duration, sourceWidth+"x"+sourceHeight);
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

    private void run(List<String> command, Path output) throws Exception {
        Process process = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(output.toFile()).start();
        try {
            if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                process.destroyForcibly(); throw new IllegalStateException("Video processing timed out");
            }
        } catch (InterruptedException ex) {
            process.destroyForcibly(); throw ex;
        }
        if (process.exitValue() != 0) throw new IllegalArgumentException("The media file could not be decoded.");
    }

    private void upload(String bucket, Path file, String key, String type) throws Exception {
        try (InputStream stream = Files.newInputStream(file)) {
            minioClient.putObject(PutObjectArgs.builder().bucket(bucket).object(key)
                    .stream(stream,Files.size(file),-1).contentType(type).build());
        }
    }
}
