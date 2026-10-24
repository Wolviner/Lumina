package com.Lumina.repository.content;

import com.Lumina.entity.content.Tag;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface TagRepository extends JpaRepository<Tag, UUID>{
    boolean existsByNameOrSlug(String name, String slug);
    boolean existsByIdNotAndNameOrIdNotAndSlug(UUID nameId, String name, UUID slugId, String slug);
}
