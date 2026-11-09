package com.Lumina.repository.academy;
import com.Lumina.entity.academy.Batch;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
public interface BatchRepository extends JpaRepository<Batch,UUID> { boolean existsByNameIgnoreCase(String name); }
