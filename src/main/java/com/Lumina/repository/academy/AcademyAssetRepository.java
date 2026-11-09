package com.Lumina.repository.academy;
import com.Lumina.entity.academy.AcademyAsset;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
public interface AcademyAssetRepository extends JpaRepository<AcademyAsset,UUID> {  }
