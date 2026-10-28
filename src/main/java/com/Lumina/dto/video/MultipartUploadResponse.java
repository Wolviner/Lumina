package com.Lumina.dto.video;

import com.Lumina.entity.content.VideoStatus;
import java.util.*;

public record MultipartUploadResponse(UUID videoId, long partSize, int totalParts, String fileName,
        long fileSize, String contentType, List<Integer> completedParts, boolean uploaded, VideoStatus status) {}
