package com.expensetracker.service.impl;

import com.expensetracker.dto.ApiResponse;
import com.expensetracker.dto.CreateActionRequest;
import com.expensetracker.dto.CreateActionResponse;
import com.expensetracker.entity.Action;
import com.expensetracker.exception.ActionAlreadyExistsException;
import com.expensetracker.exception.ResourceNotFoundException;
import com.expensetracker.mapper.ActionMapper;
import com.expensetracker.repository.ActionRepository;
import com.expensetracker.repository.ResourceActionRepository;
import com.expensetracker.service.ActionService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ActionServiceImpl implements ActionService {
    private final ActionMapper actionMapper;
    private final ActionRepository actionRepository;
    private final ResourceActionRepository resourceActionRepository;

    @Override
    @Transactional
    public ApiResponse<CreateActionResponse> createAction(CreateActionRequest request) {

        String actionName = request.getActionName().trim();

        if (actionRepository.existsByActionNameIgnoreCase(actionName)) {
            throw new ActionAlreadyExistsException(
                    "Action already exists with name: " + actionName);
        }

        String actionKey = generateActionKey(actionName);

        if (actionRepository.existsByActionKeyIgnoreCase(actionKey)) {
            throw new ActionAlreadyExistsException(
                    "Action already exists with key: " + actionKey);
        }

        Action action = new Action(actionKey, actionName, request.getDescription());

        Action savedAction;
        try {
            savedAction = actionRepository.save(action);
        } catch (DataIntegrityViolationException e) {
            throw new ActionAlreadyExistsException(
                    "Action already exists with name or key: " + actionName);
        }

        CreateActionResponse response =
                actionMapper.entityToCreateActionResponse(savedAction);

        return ApiResponse.<CreateActionResponse>builder()
                .status(HttpStatus.CREATED)
                .message("Action created successfully")
                .data(response)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public ApiResponse<List<CreateActionResponse>> getAllActions() {
        List<CreateActionResponse> actions = actionRepository.findAll().stream()
                .map(actionMapper::entityToCreateActionResponse)
                .toList();

        return ApiResponse.<List<CreateActionResponse>>builder()
                .status(HttpStatus.OK)
                .message("Actions fetched successfully")
                .data(actions)
                .build();
    }

    @Override
    @Transactional
    public ApiResponse<CreateActionResponse> updateAction(Long id, CreateActionRequest request) {
        Action action = actionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Action not found with id: " + id));

        String trimmedName = request.getActionName().trim();
        if (!action.getActionName().equalsIgnoreCase(trimmedName)
                && actionRepository.existsByActionNameIgnoreCase(trimmedName)) {
            throw new ActionAlreadyExistsException("Action already exists with name: " + trimmedName);
        }

        action.setActionName(trimmedName);
        action.setDescription(request.getDescription());
        Action saved = actionRepository.save(action);

        return ApiResponse.<CreateActionResponse>builder()
                .status(HttpStatus.OK)
                .message("Action updated successfully")
                .data(actionMapper.entityToCreateActionResponse(saved))
                .build();
    }

    @Override
    @Transactional
    public ApiResponse<Void> deleteAction(Long id) {
        Action action = actionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Action not found with id: " + id));

        if (resourceActionRepository.existsByActionId(id)) {
            throw new IllegalArgumentException("Cannot delete action while it is mapped to resources");
        }

        actionRepository.delete(action);
        return ApiResponse.<Void>builder()
                .status(HttpStatus.OK)
                .message("Action deleted successfully")
                .build();
    }

    private String generateActionKey(String actionName) {
        return actionName
                .trim()
                .toUpperCase()
                .replaceAll("[^A-Z0-9\\s]", "")
                .trim()
                .replaceAll("\\s+", "_");
    }
}
