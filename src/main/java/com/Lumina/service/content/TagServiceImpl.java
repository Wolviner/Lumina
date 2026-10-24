package com.Lumina.service.content;

import com.Lumina.dto.content.*;
import com.Lumina.dto.common.PagedResponse;
import com.Lumina.entity.content.Tag;
import com.Lumina.exception.ResourceNotFoundException;
import com.Lumina.repository.content.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TagServiceImpl implements TagService {
    private final TagRepository tags;
    private final CourseRepository courses;

    public PagedResponse<TagResponse> list(Pageable pageable) {
        return PagedResponse.from(tags.findAll(pageable).map(this::response));
    }
    public TagResponse get(UUID id) { return response(find(id)); }

    @Transactional
    public TagResponse create(TagRequest request) {
        Tag tag = new Tag();
        apply(tag, request);
        return response(tags.save(tag));
    }

    @Transactional
    public TagResponse update(UUID id, TagRequest request) {
        Tag tag = find(id);
        apply(tag, request);
        return response(tags.save(tag));
    }

    @Transactional
    public void delete(UUID id) {
        Tag tag = find(id);
        if (courses.hasTagReferences(id)) throw new IllegalStateException("Tag is used by a course");
        tags.delete(tag);
    }

    private Tag find(UUID id) {
        return tags.findById(id).orElseThrow(() -> new ResourceNotFoundException("Tag not found"));
    }

    private void apply(Tag tag, TagRequest request) {
        boolean duplicate = tag.getId() == null
                ? tags.existsByNameOrSlug(request.getName(), request.getSlug())
                : tags.existsByIdNotAndNameOrIdNotAndSlug(tag.getId(), request.getName(), tag.getId(), request.getSlug());
        if (duplicate) throw new IllegalStateException("Tag name or slug already exists");
        tag.setName(request.getName());
        tag.setSlug(request.getSlug());
    }

    private TagResponse response(Tag tag) { return new TagResponse(tag.getId(), tag.getName(), tag.getSlug()); }
}
