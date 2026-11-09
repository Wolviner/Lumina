package com.Lumina.service;

import com.Lumina.entity.content.*;
import com.Lumina.exception.*;
import com.Lumina.repository.VideoRepository;
import com.Lumina.repository.content.LessonRepository;
import com.Lumina.service.content.ContentAccessService;
import io.minio.*;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class VideoStreamService {
    private final MinioClient minioClient;
    private final VideoRepository videoRepository;
    private final LessonRepository lessonRepository;
    private final ContentAccessService access;
    private final com.Lumina.service.academy.AcademyService academy;

    private Video authorize(UUID id, boolean preview) {
        Video video = videoRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Video not found"));
        Lesson lesson = lessonRepository.findByVideoId(id).orElse(null);
        if (lesson == null) {
            if(preview) throw new UnauthorizedException("Academy recordings do not have public previews");
            academy.requireVideo(id);
            if(video.getStatus()!=VideoStatus.READY) throw new IllegalStateException("Recording is still processing");
            return video;
        }
        Course course = access.requireCourse(lesson.getCourse().getId());
        if (preview) {
            if (!course.isPublished() || lesson.getStatus() != LessonStatus.PUBLISHED || !Boolean.TRUE.equals(lesson.getIsFreePreview()))
                throw new UnauthorizedException("This video is not available for public preview");
        } else {
            access.requireLearningAccess(course);
            if (!access.canManage(course) && lesson.getStatus() != LessonStatus.PUBLISHED)
                throw new UnauthorizedException("This lesson is not published");
        }
        if (video.getStatus() != VideoStatus.READY) throw new IllegalStateException("This video is still processing or needs to be uploaded again");
        return video;
    }

    public byte[] getHlsFile(UUID id, String path, HttpServletRequest request) { return file(id,path,false); }
    public byte[] getPreviewFile(UUID id, String path) { return file(id,path,true); }
    public byte[] getEncryptionKey(UUID id, HttpServletRequest request) { return file(id,"key",false); }
    public byte[] getManifest(UUID id,String path,HttpServletRequest request) { return file(id,normalizeLegacy(id,path),false); }
    public byte[] getSegment(UUID id,String path,HttpServletRequest request) { return file(id,normalizeLegacy(id,path),false); }
    public byte[] getPreviewManifest(UUID id,String path) { return file(id,normalizeLegacy(id,path),true); }

    private byte[] file(UUID id, String path, boolean preview) {
        validatePath(path);
        Video video = authorize(id,preview);
        if (path.equals("key")) {
            if (video.getEncryptionKey() == null) throw new IllegalStateException("Video encryption key is unavailable");
            return HexFormat.of().parseHex(video.getEncryptionKey());
        }
        try (var input = minioClient.getObject(GetObjectArgs.builder().bucket(video.getBucketName())
                .object(storagePrefix(video) + path).build())) {
            byte[] data = input.readAllBytes();
            if (path.endsWith(".m3u8")) return rewrite(id,path,new String(data,StandardCharsets.UTF_8),preview).getBytes(StandardCharsets.UTF_8);
            return data;
        } catch (IllegalArgumentException ex) { throw ex; }
        catch (Exception ex) { throw new ResourceNotFoundException("Video content is unavailable"); }
    }

    private String storagePrefix(Video video) {
        String manifest = video.getManifestUrl();
        return manifest == null ? "hls/" + video.getId() + "/" : manifest.substring(0, manifest.lastIndexOf('/') + 1);
    }

    private String normalizeLegacy(UUID id,String path) {
        String prefix="hls/"+id+"/";
        return path.startsWith(prefix)?path.substring(prefix.length()):path;
    }

    private void validatePath(String path) {
        if (path == null || path.contains("..") || path.startsWith("/") || !path.matches("[A-Za-z0-9_./-]+")
                || !(path.equals("key") || path.endsWith(".m3u8") || path.endsWith(".ts") || path.endsWith(".m4s") || path.endsWith(".mp4")))
            throw new IllegalArgumentException("Invalid video path");
    }

    String rewrite(UUID id,String path,String playlist,boolean preview) {
        String prefix="/api/v1/videos/"+id+(preview?"/preview/":"/hls/");
        String directory=path.contains("/")?path.substring(0,path.lastIndexOf('/')+1):"";
        StringBuilder output=new StringBuilder();
        for (String original:playlist.split("\\R")) {
            String line=original.trim();
            if (line.startsWith("#EXT-X-KEY")) line=line.replaceAll("URI=\"[^\"]+\"", "URI=\""+prefix+"key\"");
            else if (!line.isBlank() && !line.startsWith("#")) {
                String relative=directory+line; validatePath(relative); line=prefix+relative;
            }
            output.append(line).append('\n');
        }
        return output.toString();
    }
}
