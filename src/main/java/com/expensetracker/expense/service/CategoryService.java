package com.expensetracker.expense.service;

import com.expensetracker.expense.dto.CategoryCreateRequest;
import com.expensetracker.expense.dto.CategoryResponse;

import java.util.List;

public interface CategoryService {
    CategoryResponse create(CategoryCreateRequest request);
    CategoryResponse update(Integer id, CategoryCreateRequest request);
    void delete(Integer id);
    CategoryResponse getById(Integer id);
    List<CategoryResponse> getAll(String scope);
}
