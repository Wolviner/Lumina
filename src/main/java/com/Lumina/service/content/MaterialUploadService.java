package com.Lumina.service.content;

import com.Lumina.dto.content.*;
import com.Lumina.entity.content.*;
import com.Lumina.exception.ResourceNotFoundException;
import com.Lumina.repository.content.LessonRepository;
import io.minio.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import java.util.*;

@Service
@RequiredArgsConstructor
public class MaterialUploadService {
    private final ContentAccessService access;
    private final LessonRepository lessons;
    private final MaterialService materials;
    private final MinioClient minio;
    @Value("${storage.bucket}") private String bucket;

    public MaterialResponse upload(UUID courseId, MultipartFile file, String title, String description,
            UUID lessonId, AccessType accessType, boolean downloadable) {
        access.requireOwner(courseId);
        if (lessonId != null && lessons.findByIdAndCourseId(lessonId,courseId).isEmpty())
            throw new ResourceNotFoundException("Lesson not found in this course");
        if (file.isEmpty() || file.getSize() > 100L*1024*1024)
            throw new IllegalArgumentException("Documents must be between 1 byte and 100 MB.");
        if (title == null || title.isBlank() || title.length() > 200)
            throw new IllegalArgumentException("A document title of up to 200 characters is required.");
        String name=Objects.requireNonNullElse(file.getOriginalFilename(),"document").replaceAll("[^a-zA-Z0-9._-]","_");
        name=name.substring(Math.max(0,name.length()-150));
        String extension=name.contains(".")?name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT):"";
        MaterialFileType type=switch(extension) {
            case "pdf" -> MaterialFileType.PDF;
            case "zip" -> MaterialFileType.ZIP;
            case "doc","docx","ppt","pptx","xls","xlsx","txt","md","csv" -> MaterialFileType.DOCUMENT;
            case "java","js","ts","py","ipynb","json","css","cpp","c" -> MaterialFileType.CODE;
            case "mp3","wav","m4a","ogg" -> MaterialFileType.AUDIO;
            case "png","jpg","jpeg","webp" -> MaterialFileType.OTHER;
            default -> throw new IllegalArgumentException("Choose a PDF, Office document, text/code file, ZIP, image, or audio resource.");
        };
        String key="materials/"+courseId+"/"+UUID.randomUUID()+"/"+name;
        try (var stream=file.getInputStream()) {
            if (!minio.bucketExists(BucketExistsArgs.builder().bucket(bucket).build()))
                minio.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            minio.putObject(PutObjectArgs.builder().bucket(bucket).object(key)
                    .stream(stream,file.getSize(),-1).contentType(Objects.requireNonNullElse(file.getContentType(),"application/octet-stream")).build());
        } catch (Exception ex) { throw new IllegalStateException("Document upload failed. Please try again.",ex); }
        MaterialRequest request=new MaterialRequest();
        request.setTitle(title.trim());request.setDescription(description);request.setLessonId(lessonId);
        request.setFileType(type);request.setBucketName(bucket);request.setObjectKey(key);
        request.setFileSizeBytes(file.getSize());request.setAccessType(accessType);request.setIsDownloadable(downloadable);
        try { return materials.create(courseId,request); }
        catch (RuntimeException ex) {
            try { minio.removeObject(RemoveObjectArgs.builder().bucket(bucket).object(key).build()); }
            catch (Exception ignored) { /* Retain the object for storage reconciliation. */ }
            throw ex;
        }
    }
}
