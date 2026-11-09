package com.Lumina.service.academy;

import com.Lumina.entity.academy.*;
import com.Lumina.repository.academy.*;
import com.Lumina.exception.*;
import com.Lumina.util.SecurityUtils;
import io.minio.*;
import io.minio.http.Method;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import java.util.*;
import java.util.concurrent.TimeUnit;

@Service
public class AcademyStorage {
    private final MinioClient minio;
    private final AcademyAssetRepository assets;
    private final AcademyService academy;
    private final MinioClient browserStorage;
    public AcademyStorage(MinioClient minio,AcademyAssetRepository assets,AcademyService academy,
        @org.springframework.beans.factory.annotation.Qualifier("browserStorage") MinioClient browserStorage) {
        this.minio=minio;this.assets=assets;this.academy=academy;this.browserStorage=browserStorage;
    }
    @Value("${storage.bucket}") private String bucket;
    public AcademyAsset upload(MultipartFile file) {
        if(file.isEmpty()||file.getSize()>100L*1024*1024)throw new IllegalArgumentException("Choose a file up to 100 MB");
        String name=Objects.requireNonNullElse(file.getOriginalFilename(),"document").replaceAll("[^a-zA-Z0-9._-]","_");name=name.substring(Math.max(0,name.length()-150));
        String ext=name.contains(".")?name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT):"";
        String type=switch(ext){case "pdf"->"application/pdf";case "png"->"image/png";case "jpg","jpeg"->"image/jpeg";case "webp"->"image/webp";case "doc","docx","ppt","pptx","xls","xlsx","txt","csv","zip"->"application/octet-stream";default->throw new IllegalArgumentException("Choose a PDF, Office document, text, ZIP or image file");};
        var a=new AcademyAsset();a.setUploadedBy(SecurityUtils.getCurrentUserId());a.setFilename(name);a.setContentType(type);a.setSizeBytes(file.getSize());a.setObjectKey("academy/"+UUID.randomUUID()+"/"+name);
        try(var stream=file.getInputStream()) {
            if(!minio.bucketExists(BucketExistsArgs.builder().bucket(bucket).build()))minio.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            minio.putObject(PutObjectArgs.builder().bucket(bucket).object(a.getObjectKey()).stream(stream,file.getSize(),-1).contentType(type).build());
            return assets.save(a);
        }catch(Exception ex){throw new IllegalStateException("Attachment upload failed. Please retry.",ex);}
    }
    public Map<String,String> open(UUID postId,boolean answer) {
        var p=academy.requireVisible(postId);
        var release=answer?p.getAnswerReleaseAt():p.getQuestionReleaseAt();
        if(!SecurityUtils.hasRole("ADMIN")&&release!=null&&release.isAfter(java.time.Instant.now()))throw new UnauthorizedException("This attachment has not been released");
        UUID id=answer?p.getAnswerAssetId():p.getAssetId();
        var a=assets.findById(Objects.requireNonNullElse(id,new UUID(0,0))).orElseThrow(()->new ResourceNotFoundException("No attachment uploaded"));
        try {
            long seconds=60;
            if(!SecurityUtils.hasRole("ADMIN")&&p.getAvailableUntil()!=null)seconds=Math.max(1,Math.min(seconds,java.time.Duration.between(java.time.Instant.now(),p.getAvailableUntil()).getSeconds()));
            String url=browserStorage.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder().method(Method.GET).bucket(bucket).object(a.getObjectKey()).expiry((int)seconds,TimeUnit.SECONDS)
                .extraQueryParams(Map.of("response-content-disposition","attachment; filename=\""+a.getFilename()+"\"")).build());
            academy.log(answer?"ANSWER_SHEET":p.getKind()==AcademyPost.Kind.EXAM?"QUESTION_PAPER":p.getKind().name(),p.getId(),p.getTitle());
            return Map.of("url",url,"filename",a.getFilename());
        }catch(Exception ex){throw new IllegalStateException("Could not open attachment",ex);}
    }
}
