package com.Lumina.repository.academy;
import com.Lumina.entity.academy.AcademyMark;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
public interface AcademyMarkRepository extends JpaRepository<AcademyMark,UUID> { java.util.List<AcademyMark> findByExamId(UUID examId); java.util.Optional<AcademyMark> findByExamIdAndStudentId(UUID examId, UUID studentId); }
