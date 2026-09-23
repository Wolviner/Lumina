package com.Lumina.service;

import com.Lumina.entity.content.Video;
import com.Lumina.entity.content.VideoStatus;
import com.Lumina.entity.content.VideoVariant;
import com.Lumina.repository.VideoRepository;
import com.Lumina.repository.VideoVariantRepository;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class FFmpegService {

    private final MinioClient minioClient;
    private final VideoRepository videoRepository;
    private final VideoVariantRepository videoVariantRepository;

    @Value("${storage.bucket}")
    private String bucket;

    @Async("taskExecutor")
    public void convertToHls(Video video) {
        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("hls-" + video.getId());

            // 1. Download raw video from MinIO to temp
            Path rawFile = tempDir.resolve("input.mp4");
            minioClient.downloadObject(
                    io.minio.DownloadObjectArgs.builder()
                            .bucket(video.getBucketName())
                            .object(video.getObjectKey())
                            .filename(rawFile.toString())
                            .build()
            );

            // 2. Generate encryption key (16 bytes for AES-128)
            byte[] encryptionKey = new byte[16];
            new java.security.SecureRandom().nextBytes(encryptionKey);
            String keyHex = bytesToHex(encryptionKey);

            // Save key to DB (or KMS in production)
            video.setEncryptionKey(keyHex);

            // 3. Run FFmpeg for multi-quality HLS
            // This creates: master.m3u8, 1080p.m3u8, 720p.m3u8, etc.
            convertQuality(tempDir, rawFile, "1080p", 1920, 1080, 5000000, keyHex, video);
            convertQuality(tempDir, rawFile, "720p", 1280, 720, 2500000, keyHex, video);
            convertQuality(tempDir, rawFile, "480p", 854, 480, 1000000, keyHex, video);

            // 4. Upload HLS files to MinIO
            String hlsPrefix = String.format("hls/%s/", video.getId());
            uploadHlsFiles(tempDir, hlsPrefix, video);

            // 5. Update video record
            video.setManifestUrl(hlsPrefix + "master.m3u8");
            video.setStatus(VideoStatus.READY);
            videoRepository.save(video);

            // 6. Cleanup temp files
            deleteDirectory(tempDir.toFile());

        } catch (Exception e) {
            log.error("FFmpeg conversion failed for video {}", video.getId(), e);
            throw new RuntimeException("Video processing failed", e);
        }
    }

    private void convertQuality(Path tempDir, Path input, String quality, int width, int height,
                                int bitrate, String keyHex, Video video) throws Exception {

        Path outputDir = tempDir.resolve(quality);
        Files.createDirectories(outputDir);

        String keyInfoPath = createKeyInfoFile(tempDir, keyHex, video);

        ProcessBuilder pb = new ProcessBuilder(
                "ffmpeg",
                "-i", input.toString(),
                "-c:v", "libx264",
                "-preset", "fast",
                "-crf", "23",
                "-s", width + "x" + height,
                "-b:v", bitrate + "",
                "-c:a", "aac",
                "-b:a", "128k",
                "-hls_time", "10",           // 10-second segments
                "-hls_key_info_file", keyInfoPath,
                "-hls_playlist_type", "vod",
                "-f", "hls",
                outputDir.resolve("playlist.m3u8").toString()
        );

        pb.inheritIO();
        Process process = pb.start();
        int exitCode = process.waitFor();

        if (exitCode != 0) {
            throw new RuntimeException("FFmpeg failed with exit code: " + exitCode);
        }
    }

    private String createKeyInfoFile(Path tempDir, String keyHex, Video video) throws Exception {
        // FFmpeg key_info format:
        // key URI
        // key file path
        //
        // We use a placeholder URI that our Spring Boot app will resolve
        Path keyFile = tempDir.resolve("enc.key");
        Files.write(keyFile, hexToBytes(keyHex));

        Path keyInfo = tempDir.resolve("key_info");
        String keyUri =
                "/api/v1/videos/"
                        + video.getId()
                        + "/hls/key";
//        String keyUri = "https://your-api.com/api/v1/videos/key"; // Spring Boot serves this
        Files.write(keyInfo, String.format("%s\n%s\n", keyUri, keyFile.toAbsolutePath()).getBytes());

        return keyInfo.toString();
    }

    private void uploadHlsFiles(Path tempDir, String prefix, Video video) throws Exception {
        // Upload master playlist
        Path masterPlaylist = createMasterPlaylist(tempDir);
        uploadFile(masterPlaylist, prefix + "master.m3u8", "application/vnd.apple.mpegurl");

        // Upload segments and playlists for each quality
        for (String quality : new String[]{"1080p", "720p", "480p"}) {
            Path qualityDir = tempDir.resolve(quality);
            File[] files = qualityDir.toFile().listFiles();
            if (files == null) continue;

            for (File file : files) {
                String contentType = file.getName().endsWith(".m3u8")
                        ? "application/vnd.apple.mpegurl"
                        : "video/mp2t";
                uploadFile(file.toPath(), prefix + quality + "/" + file.getName(), contentType);
            }

            // Save variant record
            VideoVariant variant = VideoVariant.builder()
                    .video(video)
                    .quality(quality)
                    .objectKey(prefix + quality + "/playlist.m3u8")
                    .width(quality.equals("1080p") ? 1920 : quality.equals("720p") ? 1280 : 854)
                    .height(quality.equals("1080p") ? 1080 : quality.equals("720p") ? 720 : 480)
                    .bandwidth(quality.equals("1080p") ? 5000000 : quality.equals("720p") ? 2500000 : 1000000)
                    .build();
            videoVariantRepository.save(variant);
        }
    }

    private Path createMasterPlaylist(Path tempDir) throws Exception {
        Path master = tempDir.resolve("master.m3u8");
        String content = "#EXTM3U\n" +
                "#EXT-X-VERSION:3\n" +
                "#EXT-X-STREAM-INF:BANDWIDTH=5000000,RESOLUTION=1920x1080\n" +
                "1080p/playlist.m3u8\n" +
                "#EXT-X-STREAM-INF:BANDWIDTH=2500000,RESOLUTION=1280x720\n" +
                "720p/playlist.m3u8\n" +
                "#EXT-X-STREAM-INF:BANDWIDTH=1000000,RESOLUTION=854x480\n" +
                "480p/playlist.m3u8\n";
        Files.write(master, content.getBytes());
        return master;
    }

    private void uploadFile(Path filePath, String objectKey, String contentType) throws Exception {
        minioClient.putObject(
                PutObjectArgs.builder()
                        .bucket(bucket)
                        .object(objectKey)
                        .stream(Files.newInputStream(filePath), Files.size(filePath), -1)
                        .contentType(contentType)
                        .build()
        );
    }

    private void deleteDirectory(File directory) {
        if (directory.isDirectory()) {
            File[] files = directory.listFiles();
            if (files != null) {
                for (File file : files) {
                    deleteDirectory(file);
                }
            }
        }
        directory.delete();
    }

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    private static byte[] hexToBytes(String hex) {
        byte[] bytes = new byte[hex.length() / 2];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) Integer.parseInt(hex.substring(2 * i, 2 * i + 2), 16);
        }
        return bytes;
    }
}