package com.expensetracker.expense.service.impl;

import com.expensetracker.entity.User;
import com.expensetracker.exception.CategoryNotFoundException;
import com.expensetracker.exception.UserNotFoundException;
import com.expensetracker.expense.dto.CategoryCreateRequest;
import com.expensetracker.expense.dto.CategoryResponse;
import com.expensetracker.expense.entity.Category;
import com.expensetracker.expense.repository.CategoryRepository;
import com.expensetracker.expense.repository.ExpenseRepository;
import com.expensetracker.expense.service.CategoryService;
import com.expensetracker.repository.UserRepository;
import com.expensetracker.security.CustomUserDetails;
import com.expensetracker.security.SecurityConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CategoryServiceImpl implements CategoryService {

    private final CategoryRepository categoryRepository;
    private final ExpenseRepository expenseRepository;
    private final UserRepository userRepository;

    @Override
    @Transactional
    public CategoryResponse create(CategoryCreateRequest request) {
        User user = getCurrentUser();
        String trimmedName = request.getName().trim();

        if (categoryRepository.existsByIsGlobalTrueAndNameIgnoreCase(trimmedName)
                || categoryRepository.existsByUserIdAndNameIgnoreCase(user.getId(), trimmedName)) {
            throw new IllegalArgumentException("Category already exists with name: " + trimmedName);
        }

        Category category = new Category();
        category.setName(trimmedName);
        category.setDescription(request.getDescription());
        category.setIsGlobal(false);
        category.setUser(user);

        Category saved = categoryRepository.save(category);
        return mapToResponse(saved);
    }

    @Override
    @Transactional
    public CategoryResponse update(Integer id, CategoryCreateRequest request) {
        User user = getCurrentUser();
        Category category = categoryRepository.findByIdWithUser(id)
                .orElseThrow(() -> new CategoryNotFoundException("Category not found"));

        if (category.isGlobalCategory() && !isAdmin()) {
            throw new AccessDeniedException("Default shared categories can only be modified by an administrator");
        }
        enforceOwnershipOrAdmin(category.getUser().getId(), user);

        String trimmedName = request.getName().trim();
        if (categoryRepository.existsByIsGlobalTrueAndNameIgnoreCaseAndIdNot(trimmedName, id)
                || categoryRepository.existsByUserIdAndNameIgnoreCaseAndIdNot(category.getUser().getId(), trimmedName, id)) {
            throw new IllegalArgumentException("Category already exists with name: " + trimmedName);
        }

        category.setName(trimmedName);
        category.setDescription(request.getDescription());

        Category saved = categoryRepository.save(category);
        return mapToResponse(saved);
    }

    @Override
    @Transactional
    public void delete(Integer id) {
        User user = getCurrentUser();
        Category category = categoryRepository.findByIdWithUser(id)
                .orElseThrow(() -> new CategoryNotFoundException("Category not found"));

        if (category.isGlobalCategory() && !isAdmin()) {
            throw new AccessDeniedException("Default shared categories can only be deleted by an administrator");
        }
        enforceOwnershipOrAdmin(category.getUser().getId(), user);

        if (expenseRepository.existsByCategoryId(id)) {
            throw new IllegalArgumentException("Cannot delete category because it is used by existing expenses");
        }

        categoryRepository.delete(category);
    }

    @Override
    @Transactional(readOnly = true)
    public CategoryResponse getById(Integer id) {
        User user = getCurrentUser();
        Category category = categoryRepository.findByIdWithUser(id)
                .orElseThrow(() -> new CategoryNotFoundException("Category not found"));

        if (!category.isGlobalCategory()) {
            enforceOwnershipOrAdmin(category.getUser().getId(), user);
        }
        return mapToResponse(category);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CategoryResponse> getAll(String scope) {
        User user = getCurrentUser();
        boolean orgScope = "all".equalsIgnoreCase(scope) && isAdmin();
        List<Category> categories = orgScope
                ? categoryRepository.findAllWithUser()
                : categoryRepository.findAccessibleByUserIdWithUser(user.getId());

        return categories.stream()
                .map(this::mapToResponse)
                .toList();
    }

    private void enforceOwnershipOrAdmin(Long ownerId, User currentUser) {
        if (!isAdmin() && !ownerId.equals(currentUser.getId())) {
            throw new AccessDeniedException("You do not have permission to access this category");
        }
    }

    private boolean isAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> SecurityConstants.ROLE_ADMIN.equals(a.getAuthority()));
    }

    private User getCurrentUser() {
        CustomUserDetails userDetails = (CustomUserDetails) SecurityContextHolder.getContext()
                .getAuthentication()
                .getPrincipal();
        return userRepository.findById(userDetails.getUserId())
                .orElseThrow(() -> new UserNotFoundException("User not found"));
    }

    private CategoryResponse mapToResponse(Category category) {
        CategoryResponse response = new CategoryResponse();
        response.setId(category.getId());
        response.setName(category.getName());
        response.setDescription(category.getDescription());
        response.setUserId(category.getUser().getId());
        response.setUserFullName(category.isGlobalCategory() ? "Default (All Users)" : category.getUser().getFullName());
        response.setGlobal(category.isGlobalCategory());
        response.setCreatedAt(category.getCreatedAt());
        return response;
    }
}
