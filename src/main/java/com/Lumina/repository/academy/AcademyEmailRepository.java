package com.Lumina.repository.academy;
import com.Lumina.entity.academy.AcademyEmail;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import java.util.*;
public interface AcademyEmailRepository extends JpaRepository<AcademyEmail,UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from AcademyEmail e where e.sent=false and e.attempts<5 order by e.createdAt")
    List<AcademyEmail> pending(Pageable page);
    long countBySentFalse();
}
