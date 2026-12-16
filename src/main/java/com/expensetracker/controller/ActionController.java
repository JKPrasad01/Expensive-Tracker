package com.expensetracker.controller;

import com.expensetracker.dto.ApiResponse;
import com.expensetracker.dto.CreateActionRequest;
import com.expensetracker.dto.CreateActionResponse;
import com.expensetracker.service.ActionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/actions")
@RequiredArgsConstructor
public class ActionController {

    private final ActionService actionService;

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<CreateActionResponse>> createAction(
            @RequestBody @Valid CreateActionRequest createActionRequest) {

        ApiResponse<CreateActionResponse> response =
            actionService.createAction(createActionRequest);

        return ResponseEntity.status(HttpStatus.CREATED)
            .body(response);
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<CreateActionResponse>>> getAllActions() {
        return ResponseEntity.ok(actionService.getAllActions());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<CreateActionResponse>> updateAction(
            @PathVariable Long id,
            @RequestBody @Valid CreateActionRequest request) {
        return ResponseEntity.ok(actionService.updateAction(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Void>> deleteAction(@PathVariable Long id) {
        return ResponseEntity.ok(actionService.deleteAction(id));
    }
}
