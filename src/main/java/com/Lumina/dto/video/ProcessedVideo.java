package com.Lumina.dto.video;

import java.util.List;

public record ProcessedVideo(String encryptionKey, int duration, String resolution, String manifest,
                             List<Variant> variants) {
    public record Variant(String quality, int width, int height, int bandwidth, String objectKey) {}
}
