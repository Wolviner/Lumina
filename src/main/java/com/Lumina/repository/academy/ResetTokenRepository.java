package com.Lumina.repository.academy;
import com.Lumina.entity.identity.PasswordResetToken;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import jakarta.persistence.LockModeType;
public interface ResetTokenRepository extends JpaRepository<PasswordResetToken,UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE) Optional<PasswordResetToken> findByTokenHash(String hash);
}
