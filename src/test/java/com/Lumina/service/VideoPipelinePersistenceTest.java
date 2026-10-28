package com.Lumina.service;

import com.Lumina.dto.video.*;
import com.Lumina.entity.content.*;
import com.Lumina.entity.identity.*;
import com.Lumina.repository.*;
import com.Lumina.repository.content.*;
import com.Lumina.service.content.CourseService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;
import static org.junit.jupiter.api.Assertions.*;

/** Real PostgreSQL locks and transactions: these races cannot be verified with repository mocks. */
@SpringBootTest(properties = "media.pipeline.enabled=false")
class VideoPipelinePersistenceTest {
    @Autowired VideoJobs jobs;
    @Autowired VideoProcessingFinalizer finalizer;
    @Autowired VideoRepository videos;
    @Autowired VideoJobRepository jobRows;
    @Autowired UserRepository users;
    @Autowired CourseRepository courses;
    @Autowired LessonRepository lessons;
    @Autowired CourseService courseService;
    @Autowired TransactionTemplate transactions;
    @Autowired JdbcTemplate jdbc;
    record Fixture(UUID owner, UUID course, List<UUID> videos) {}
    final List<UUID> createdVideos=new ArrayList<>();

    @org.junit.jupiter.api.AfterEach
    void cleanupJobs() {
        createdVideos.forEach(id -> jdbc.update("delete from video_jobs where video_id=?",id));
    }

    Fixture fixture(int count, boolean enqueue) {
        Fixture fixture=transactions.execute(tx -> {
            var owner=users.saveAndFlush(User.builder().email(UUID.randomUUID()+"@pipeline.test")
                    .fullName("Pipeline mentor").roles(Set.of(RoleType.MENTOR)).build());
            var course=courses.saveAndFlush(Course.builder().title("Pipeline").slug("pipeline-"+UUID.randomUUID())
                    .mentor(owner).price(BigDecimal.ZERO).build());
            List<UUID> ids=new ArrayList<>();
            for(int i=0;i<count;i++) {
                var lesson=lessons.saveAndFlush(Lesson.builder().course(course).title("Lesson "+i).position(i).build());
                var video=videos.saveAndFlush(Video.builder().lesson(lesson).uploadedBy(owner.getId())
                        .bucketName("test").objectKey("raw/test").build());
                lesson.setVideo(video); ids.add(video.getId());
                if(enqueue) jobs.enqueue(video);
            }
            return new Fixture(owner.getId(),course.getId(),ids);
        });
        createdVideos.addAll(fixture.videos());
        return fixture;
    }
    UUID jobId(UUID video) { return transactions.execute(tx -> videos.findById(video).orElseThrow().getProcessingJobId()); }
    <T> List<T> race(Supplier<T> action) throws Exception {
        var start=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(2)) {
            List<Future<T>> futures=new ArrayList<>();
            for(int i=0;i<2;i++) futures.add(pool.submit(() -> { start.await(); return action.get(); }));
            start.countDown();
            return List.of(futures.get(0).get(15,TimeUnit.SECONDS),futures.get(1).get(15,TimeUnit.SECONDS));
        }
    }
    ProcessedVideo output(ProcessingTask task,int duration) {
        return new ProcessedVideo("00112233445566778899aabbccddeeff",duration,"640x360",task.outputPrefix()+"master.m3u8",
                List.of(new ProcessedVideo.Variant("source",640,360,800000,task.outputPrefix()+"source/playlist.m3u8")));
    }

    @Test void simultaneousConfirmationCreatesExactlyOneOutboxJob() throws Exception {
        var fixture=fixture(1,false); UUID videoId=fixture.videos().getFirst();
        var results=race(() -> transactions.execute(tx -> {
            courses.lockById(fixture.course());
            var video=videos.lockById(videoId).orElseThrow(); jobs.enqueue(video); return video.getProcessingJobId();
        }));
        assertEquals(results.getFirst(),results.getLast());
        assertEquals(1,jdbc.queryForObject("select count(*) from video_jobs where video_id=?",Integer.class,videoId));
    }
    @Test void twoWorkersCannotClaimTheSameJob() throws Exception {
        var fixture=fixture(1,true); UUID id=jobId(fixture.videos().getFirst()); jobs.accept(id);jobs.accept(id);
        var claims=race(jobs::claim);
        assertEquals(1,claims.stream().filter(Optional::isPresent).count());
    }
    @Test void expiredAttemptCannotPublishOrFailReclaimedWork() {
        var fixture=fixture(1,true);UUID videoId=fixture.videos().getFirst();UUID id=jobId(videoId);
        jobs.accept(id); var old=jobs.claim().orElseThrow();
        jdbc.update("update video_jobs set lease_until=? where id=?",java.sql.Timestamp.from(Instant.now().minusSeconds(1)),id);
        var current=jobs.claim().orElseThrow();
        assertNotEquals(old.token(),current.token());
        finalizer.complete(old,output(old,999));finalizer.failed(old,"Old failure",false);
        assertEquals(VideoStatus.PROCESSING,videos.findById(videoId).orElseThrow().getStatus());
        finalizer.complete(current,output(current,42));
        var ready=videos.findById(videoId).orElseThrow();
        assertEquals(VideoStatus.READY,ready.getStatus());assertEquals(42,ready.getDurationSeconds());
        assertEquals(current.outputPrefix()+"master.m3u8",ready.getManifestUrl());
    }
    @Test void concurrentCompletionsPreserveTotalsAndPublishAllLessons() throws Exception {
        var fixture=fixture(2,true);
        courseService.publishCourse(fixture.course(),fixture.owner());
        fixture.videos().forEach(id -> jobs.accept(jobId(id)));
        var first=jobs.claim().orElseThrow();var second=jobs.claim().orElseThrow();
        try(var pool=Executors.newFixedThreadPool(2)) {
            var a=pool.submit(() -> finalizer.complete(first,output(first,40)));
            var b=pool.submit(() -> finalizer.complete(second,output(second,60)));
            a.get(15,TimeUnit.SECONDS);b.get(15,TimeUnit.SECONDS);
        }
        transactions.executeWithoutResult(tx -> {
            var course=courses.findById(fixture.course()).orElseThrow();
            assertEquals(100,course.getTotalDurationSeconds()); assertEquals(2,course.getTotalLessons());
            assertEquals(CourseStatus.PUBLISHED,course.getStatus()); assertFalse(course.isPublishWhenReady());
            assertTrue(lessons.findByCourseIdOrderByPositionAscIdAsc(course.getId()).stream().allMatch(l -> l.getStatus()==LessonStatus.PUBLISHED));
        });
    }

    @Test void cancelingPublicationKeepsCompletedCoursePrivate() {
        var fixture=fixture(1,true);
        courseService.publishCourse(fixture.course(),fixture.owner());
        courseService.cancelPublication(fixture.course(),fixture.owner());
        jobs.accept(jobId(fixture.videos().getFirst()));var task=jobs.claim().orElseThrow();
        finalizer.complete(task,output(task,12));
        assertEquals(CourseStatus.DRAFT,courses.findById(fixture.course()).orElseThrow().getStatus());
    }

    @Test void legacyInMemoryProcessingIsBackfilledIntoDurableOutbox() {
        var fixture=fixture(1,false);UUID id=fixture.videos().getFirst();
        transactions.executeWithoutResult(tx -> videos.findById(id).orElseThrow().setStatus(VideoStatus.PROCESSING));
        assertTrue(jobs.recoverLegacyProcessing());
        UUID job=jobId(id);assertNotNull(job);
        assertEquals(VideoJob.State.PENDING,jobRows.findById(job).orElseThrow().getState());
    }
}
