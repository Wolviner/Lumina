package com.Lumina.repository.academy;
import com.Lumina.entity.academy.AcademyNotice;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
public interface AcademyNoticeRepository extends JpaRepository<AcademyNotice,UUID> { java.util.List<AcademyNotice> findTop100ByUserIdOrderByCreatedAtDesc(UUID userId); }
