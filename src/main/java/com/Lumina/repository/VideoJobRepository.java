package com.Lumina.repository;

import com.Lumina.entity.content.VideoJob;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.*;

public interface VideoJobRepository extends JpaRepository<VideoJob, UUID> {
    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select j from VideoJob j where j.id = :id")
    Optional<VideoJob> lockById(@Param("id") UUID id);

    @Query(value = """
        select * from video_jobs where state = 'PENDING'
        and (published_at is null or published_at < :cutoff)
        order by available_at limit 1 for update skip locked
        """, nativeQuery = true)
    Optional<VideoJob> nextOutbox(@Param("cutoff") Instant cutoff);

    @Query(value = """
        select * from video_jobs
        where (state = 'QUEUED' and available_at <= :now)
           or (state = 'RUNNING' and lease_until < :now)
        order by available_at limit 1 for update skip locked
        """, nativeQuery = true)
    Optional<VideoJob> nextWork(@Param("now") Instant now);

    @Modifying
    @Query("update VideoJob j set j.leaseUntil = :until where j.id = :id and j.token = :token and j.state = com.Lumina.entity.content.VideoJob.State.RUNNING")
    int renew(@Param("id") UUID id, @Param("token") UUID token, @Param("until") Instant until);
}
