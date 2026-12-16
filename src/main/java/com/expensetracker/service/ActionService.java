package com.expensetracker.service;

import com.expensetracker.dto.ApiResponse;
import com.expensetracker.dto.CreateActionRequest;
import com.expensetracker.dto.CreateActionResponse;

import java.util.List;

public interface ActionService {

    ApiResponse<CreateActionResponse> createAction(CreateActionRequest createAction);
    ApiResponse<List<CreateActionResponse>> getAllActions();
    ApiResponse<CreateActionResponse> updateAction(Long id, CreateActionRequest request);
    ApiResponse<Void> deleteAction(Long id);
}
