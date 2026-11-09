package com.Lumina.repository.academy;
import com.Lumina.entity.academy.AcademyPost;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
public interface AcademyPostRepository extends JpaRepository<AcademyPost,UUID> { java.util.List<AcademyPost> findByKindOrderByCreatedAtDesc(AcademyPost.Kind kind); boolean existsByVideoId(UUID videoId); java.util.List<AcademyPost> findByVideoId(UUID videoId); }
