package com.expensetracker.controller;

import com.expensetracker.dto.ApiResponse;
import com.expensetracker.dto.RoleRequestDTO;
import com.expensetracker.dto.RoleResponseDTO;
import com.expensetracker.service.RoleService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/role")
@RequiredArgsConstructor
@Validated
public class RoleController {
    private final RoleService roleService;

    @PostMapping("/create")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<RoleResponseDTO>> createRole(
            @RequestBody @Valid RoleRequestDTO roleRequestDTO) {
        ApiResponse<RoleResponseDTO> response = roleService.createRole(roleRequestDTO);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<RoleResponseDTO>>> getAllRoles() {
        return ResponseEntity.ok(roleService.getAllRoles());
    }

    @GetMapping("/{roleId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<RoleResponseDTO>> getRoleById(
            @PathVariable
            @Positive(message = "role id must be greater than 0")
            Integer roleId) {
        return ResponseEntity.ok(roleService.getRole(roleId));
    }

    @PutMapping("/{roleId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<RoleResponseDTO>> updateRole(
            @PathVariable @Positive Integer roleId,
            @RequestBody @Valid RoleRequestDTO roleRequestDTO) {
        return ResponseEntity.ok(roleService.updateRole(roleId, roleRequestDTO));
    }

    @DeleteMapping("/{roleId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Void>> deleteRole(
            @PathVariable @Positive Integer roleId) {
        return ResponseEntity.ok(roleService.deleteRole(roleId));
    }

    @PutMapping("/{roleId}/permissions")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<RoleResponseDTO>> assignPermissions(
            @PathVariable @Positive Integer roleId,
            @RequestBody Map<String, List<Long>> body) {
        return ResponseEntity.ok(roleService.assignPermissions(roleId, body.get("resourceActionIds")));
    }
}
