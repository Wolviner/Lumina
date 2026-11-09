package com.Lumina.repository.academy;
import com.Lumina.entity.academy.AcademyPreference;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
public interface AcademyPreferenceRepository extends JpaRepository<AcademyPreference,UUID> {  }
