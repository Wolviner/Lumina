package com.Lumina.service;

import com.Lumina.entity.content.Video;
import com.google.common.collect.HashMultimap;
import io.minio.*;
import io.minio.messages.Part;
import io.minio.http.Method;
import org.springframework.beans.factory.annotation.*;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.concurrent.TimeUnit;

@Service
public class MultipartStorage {
    private final MinioAsyncClient client;
    private final MinioClient signer;
    private final int expiry;
    public MultipartStorage(MinioAsyncClient client, @Qualifier("browserStorage") MinioClient signer,
                            @Value("${storage.upload-url-expiry:300}") int expiry) {
        this.client = client; this.signer = signer; this.expiry = expiry;
    }
    public String begin(Video video) throws Exception {
        var headers = HashMultimap.<String,String>create();
        headers.put("Content-Type", video.getContentType());
        return client.createMultipartUploadAsync(video.getBucketName(), null, video.getObjectKey(), headers, null)
                .get(60, TimeUnit.SECONDS).result().uploadId();
    }
    public String sign(Video video, int number) throws Exception {
        return signer.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder().method(Method.PUT)
                .bucket(video.getBucketName()).object(video.getObjectKey()).expiry(expiry)
                .extraQueryParams(Map.of("uploadId", video.getMultipartUploadId(), "partNumber", String.valueOf(number))).build());
    }
    public List<Part> parts(Video video) throws Exception {
        List<Part> parts = new ArrayList<>();
        int marker = 0;
        do {
            var result = client.listPartsAsync(video.getBucketName(), null, video.getObjectKey(), 1000, marker,
                    video.getMultipartUploadId(), null, null).get(60, TimeUnit.SECONDS).result();
            parts.addAll(result.partList());
            if (!result.isTruncated()) return parts;
            marker = result.nextPartNumberMarker();
        } while (true);
    }
    public void complete(Video video, List<Part> parts) throws Exception {
        client.completeMultipartUploadAsync(video.getBucketName(), null, video.getObjectKey(), video.getMultipartUploadId(),
                parts.toArray(Part[]::new), null, null).get(60, TimeUnit.SECONDS);
    }
    public void abort(Video video) throws Exception {
        client.abortMultipartUploadAsync(video.getBucketName(), null, video.getObjectKey(), video.getMultipartUploadId(), null, null)
                .get(60, TimeUnit.SECONDS);
    }
}
