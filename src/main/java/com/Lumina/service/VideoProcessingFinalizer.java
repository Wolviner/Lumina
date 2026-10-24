package com.Lumina.service;

import com.Lumina.entity.content.VideoStatus;
import com.Lumina.repository.VideoRepository;
import com.Lumina.repository.content.LessonRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class VideoProcessingFinalizer {
    private final VideoRepository videos;
    private final LessonRepository lessons;

    @Transactional
    public void complete(UUID id, String key, int duration, String resolution) {
        var video = videos.findById(id).orElseThrow();
        video.setEncryptionKey(key);
        video.setManifestUrl("hls/" + id + "/master.m3u8");
        video.setDurationSeconds(duration);
        video.setResolution(resolution);
        video.setProcessingError(null);
        video.setStatus(VideoStatus.READY);
        if (video.getLesson() != null) {
            var lesson = video.getLesson();
            lesson.setDurationSeconds(duration);
            lessons.flush();
            var course = lesson.getCourse();
            var content = lessons.findByCourseIdOrderByPositionAscIdAsc(course.getId());
            course.setTotalLessons(content.size());
            course.setTotalDurationSeconds(content.stream().mapToInt(item ->
                    item.getDurationSeconds() == null ? 0 : item.getDurationSeconds()).sum());
        }
    }
}
