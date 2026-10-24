package com.Lumina.service.content;

import com.Lumina.dto.content.*;
import com.Lumina.dto.common.PagedResponse;
import com.Lumina.entity.content.Category;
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
public class CategoryServiceImpl implements CategoryService {
    private final CategoryRepository categories;
    private final CourseRepository courses;

    public PagedResponse<CategoryResponse> list(Pageable pageable) {
        return PagedResponse.from(categories.findAll(pageable).map(this::response));
    }
    public CategoryResponse get(UUID id) { return response(find(id)); }

    @Transactional
    public CategoryResponse create(CategoryRequest request) {
        Category category = new Category();
        apply(category, request);
        return response(categories.save(category));
    }

    @Transactional
    public CategoryResponse update(UUID id, CategoryRequest request) {
        Category category = find(id);
        apply(category, request);
        return response(categories.save(category));
    }

    @Transactional
    public void delete(UUID id) {
        Category category = find(id);
        if (categories.existsByParentId(id) || courses.hasCategoryReferences(id)) {
            throw new IllegalStateException("Remove category children and course references before deleting");
        }
        categories.delete(category);
    }

    private Category find(UUID id) {
        return categories.findById(id).orElseThrow(() -> new ResourceNotFoundException("Category not found"));
    }

    private void apply(Category category, CategoryRequest request) {
        boolean duplicate = category.getId() == null ? categories.existsBySlug(request.getSlug())
                : categories.existsBySlugAndIdNot(request.getSlug(), category.getId());
        if (duplicate) throw new IllegalStateException("Category slug already exists");
        Category parent = request.getParentId() == null ? null : find(request.getParentId());
        for (Category ancestor = parent; ancestor != null; ancestor = ancestor.getParent()) {
            if (ancestor.getId().equals(category.getId())) {
                throw new IllegalArgumentException("Category parent would create a cycle");
            }
        }
        category.setName(request.getName());
        category.setSlug(request.getSlug());
        category.setDescription(request.getDescription());
        category.setIcon(request.getIcon());
        category.setDisplayOrder(request.getDisplayOrder());
        category.setParent(parent);
    }

    private CategoryResponse response(Category category) {
        return new CategoryResponse(category.getId(), category.getName(), category.getSlug(),
                category.getDescription(), category.getIcon(),
                category.getParent() == null ? null : category.getParent().getId(), category.getDisplayOrder());
    }
}
