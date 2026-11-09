package com.Lumina.repository.academy;
import com.Lumina.entity.academy.FeeAccount;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
public interface FeeAccountRepository extends JpaRepository<FeeAccount,UUID> { @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE) @org.springframework.data.jpa.repository.Query("select f from FeeAccount f where f.studentId=:id") java.util.Optional<FeeAccount> lockById(UUID id); }
