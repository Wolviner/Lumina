package com.Lumina.dto.video;

import java.util.UUID;

/** Immutable input: JPA entities and security contexts never cross executor threads. */
public record ProcessingTask(UUID jobId, UUID videoId, UUID token, int attempt,
                             String bucket, String objectKey) {
    public String outputPrefix() { return "hls/" + videoId + "/" + jobId + "/" + token + "/"; }
}
