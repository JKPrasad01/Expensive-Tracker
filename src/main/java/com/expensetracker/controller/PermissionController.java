package com.expensetracker.controller;

import com.expensetracker.dto.ApiResponse;
import com.expensetracker.dto.resourceAction.CreateResourceActionRequest;
import com.expensetracker.dto.resourceAction.ResourceActionResponse;
import com.expensetracker.entity.Action;
import com.expensetracker.entity.Resource;
import com.expensetracker.entity.ResourceAction;
import com.expensetracker.entity.Role;
import com.expensetracker.exception.ResourceNotFoundException;
import com.expensetracker.repository.ActionRepository;
import com.expensetracker.repository.ResourceActionRepository;
import com.expensetracker.repository.ResourceRepository;
import com.expensetracker.repository.RoleRepository;
import com.expensetracker.security.CustomUserDetailsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/permissions")
@RequiredArgsConstructor
public class PermissionController {

    private final ResourceActionRepository resourceActionRepository;
    private final ResourceRepository resourceRepository;
    private final ActionRepository actionRepository;
    private final RoleRepository roleRepository;
    private final CustomUserDetailsService customUserDetailsService;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<List<ResourceActionResponse>>> getAllPermissions() {
        List<ResourceActionResponse> list = resourceActionRepository.findAllWithDetails().stream()
                .map(this::toResponse)
                .toList();

        return ResponseEntity.ok(ApiResponse.<List<ResourceActionResponse>>builder()
                .status(HttpStatus.OK)
                .message("Permissions fetched successfully")
                .data(list)
                .build());
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ResponseEntity<ApiResponse<List<ResourceActionResponse>>> createPermissions(
            @Valid @RequestBody CreateResourceActionRequest request) {
        Resource resource = resourceRepository.findById(request.getResourceId())
                .orElseThrow(() -> new ResourceNotFoundException("Resource not found with id: " + request.getResourceId()));

        List<ResourceActionResponse> created = new ArrayList<>();
        for (Long actionId : request.getActionIds()) {
            Action action = actionRepository.findById(actionId)
                    .orElseThrow(() -> new ResourceNotFoundException("Action not found with id: " + actionId));

            ResourceAction ra = resourceActionRepository
                    .findByResource_ResourceKeyAndAction_ActionKey(resource.getResourceKey(), action.getActionKey())
                    .orElseGet(() -> {
                        ResourceAction newRa = new ResourceAction();
                        newRa.setResource(resource);
                        newRa.setAction(action);
                        return resourceActionRepository.save(newRa);
                    });
            created.add(toResponse(ra));
        }

        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.<List<ResourceActionResponse>>builder()
                        .status(HttpStatus.CREATED)
                        .message("Permissions mapped successfully")
                        .data(created)
                        .build());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ResponseEntity<ApiResponse<Void>> deletePermission(@PathVariable Long id) {
        ResourceAction ra = resourceActionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Permission not found with id: " + id));

        for (Role role : roleRepository.findAllWithPermissions()) {
            if (role.getResourceActions() != null && role.getResourceActions().removeIf(item -> item.getId().equals(id))) {
                roleRepository.save(role);
            }
        }
        resourceActionRepository.delete(ra);
        customUserDetailsService.evictAll();

        return ResponseEntity.ok(ApiResponse.<Void>builder()
                .status(HttpStatus.OK)
                .message("Permission deleted successfully")
                .build());
    }

    private ResourceActionResponse toResponse(ResourceAction ra) {
        String resourceKey = ra.getResource().getResourceKey();
        String actionKey = ra.getAction().getActionKey();
        return ResourceActionResponse.builder()
                .id(ra.getId())
                .resourceId(ra.getResource().getId())
                .resourceKey(resourceKey)
                .resourceName(ra.getResource().getResourceName())
                .actionId(ra.getAction().getId())
                .actionKey(actionKey)
                .actionName(ra.getAction().getActionName())
                .permissionKey(resourceKey + ":" + actionKey)
                .build();
    }
}
