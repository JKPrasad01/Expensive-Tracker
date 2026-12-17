package com.expensetracker.service.impl;

import com.expensetracker.dto.ApiResponse;
import com.expensetracker.dto.RoleRequestDTO;
import com.expensetracker.dto.RoleResponseDTO;
import com.expensetracker.entity.ResourceAction;
import com.expensetracker.entity.Role;
import com.expensetracker.exception.ResourceNotFoundException;
import com.expensetracker.exception.RoleAlreadyExistsException;
import com.expensetracker.exception.RoleNotFoundException;
import com.expensetracker.mapper.RoleMapper;
import com.expensetracker.repository.ResourceActionRepository;
import com.expensetracker.repository.RoleRepository;
import com.expensetracker.security.CustomUserDetailsService;
import com.expensetracker.security.SecurityConstants;
import com.expensetracker.service.RoleService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class RoleServiceImpl implements RoleService {
    private final RoleRepository roleRepository;
    private final ResourceActionRepository resourceActionRepository;
    private final RoleMapper roleMapper;
    private final CustomUserDetailsService customUserDetailsService;

    @Override
    @Transactional
    public ApiResponse<RoleResponseDTO> createRole(RoleRequestDTO roleRequestDTO) {
        String normalizedRoleKey = getNormalizedRoleKey(roleRequestDTO.getRoleKey());

        if (roleRepository.existsByRoleKey(normalizedRoleKey)) {
            throw new RoleAlreadyExistsException("Role already exists with key: " + normalizedRoleKey);
        }

        Role role = roleMapper.requestDtoToRole(roleRequestDTO);
        role.setRoleKey(normalizedRoleKey);
        role.setResourceActions(new ArrayList<>());

        Role savedRole = roleRepository.save(role);

        return ApiResponse.<RoleResponseDTO>builder()
                .status(HttpStatus.CREATED)
                .message("Role created successfully")
                .data(mapToDto(savedRole, 0L))
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public ApiResponse<RoleResponseDTO> getRole(Integer roleId) {
        Role role = findOrThrowWithPermissions(roleId);
        long userCount = getUserCountMap().getOrDefault(roleId, 0L);

        return ApiResponse.<RoleResponseDTO>builder()
                .status(HttpStatus.OK)
                .message("Role fetched successfully")
                .data(mapToDto(role, userCount))
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public ApiResponse<List<RoleResponseDTO>> getAllRoles() {
        Map<Integer, Long> userCounts = getUserCountMap();
        List<RoleResponseDTO> roles = roleRepository.findAllWithPermissions().stream()
                .map(role -> mapToDto(role, userCounts.getOrDefault(role.getId(), 0L)))
                .toList();

        return ApiResponse.<List<RoleResponseDTO>>builder()
                .status(HttpStatus.OK)
                .message("Roles fetched successfully")
                .data(roles)
                .build();
    }

    @Override
    @Transactional
    public ApiResponse<RoleResponseDTO> updateRole(Integer roleId, RoleRequestDTO roleRequestDTO) {
        Role role = findOrThrowWithPermissions(roleId);
        String normalizedKey = getNormalizedRoleKey(roleRequestDTO.getRoleKey());

        if (!role.getRoleKey().equals(normalizedKey)) {
            if (SecurityConstants.ROLE_ADMIN.equals(role.getRoleKey())
                    || SecurityConstants.ROLE_USER.equals(role.getRoleKey())) {
                throw new IllegalArgumentException("System role key cannot be renamed");
            }
            if (roleRepository.existsByRoleKey(normalizedKey)) {
                throw new RoleAlreadyExistsException("Role already exists with key: " + normalizedKey);
            }
            role.setRoleKey(normalizedKey);
        }

        role.setDescription(roleRequestDTO.getDescription());
        Role saved = roleRepository.save(role);
        customUserDetailsService.evictAll();

        long userCount = getUserCountMap().getOrDefault(roleId, 0L);
        return ApiResponse.<RoleResponseDTO>builder()
                .status(HttpStatus.OK)
                .message("Role updated successfully")
                .data(mapToDto(saved, userCount))
                .build();
    }

    @Override
    @Transactional
    public ApiResponse<Void> deleteRole(Integer roleId) {
        Role role = findOrThrowWithPermissions(roleId);
        if (SecurityConstants.ROLE_ADMIN.equals(role.getRoleKey())
                || SecurityConstants.ROLE_USER.equals(role.getRoleKey())) {
            throw new IllegalArgumentException("System roles cannot be deleted");
        }
        long userCount = getUserCountMap().getOrDefault(roleId, 0L);
        if (userCount > 0) {
            throw new IllegalArgumentException("Cannot delete role while users are assigned to it");
        }
        roleRepository.delete(role);
        return ApiResponse.<Void>builder()
                .status(HttpStatus.OK)
                .message("Role deleted successfully")
                .build();
    }

    @Override
    @Transactional
    public ApiResponse<RoleResponseDTO> assignPermissions(Integer roleId, List<Long> resourceActionIds) {
        Role role = findOrThrowWithPermissions(roleId);
        Set<Long> uniqueIds = resourceActionIds == null ? Set.of() : new HashSet<>(resourceActionIds);

        List<ResourceAction> selected = uniqueIds.isEmpty()
                ? new ArrayList<>()
                : resourceActionRepository.findAllById(uniqueIds);

        if (selected.size() != uniqueIds.size()) {
            throw new ResourceNotFoundException("One or more permission IDs do not exist");
        }

        role.setResourceActions(new ArrayList<>(selected));
        Role saved = roleRepository.save(role);
        customUserDetailsService.evictAll();

        long userCount = getUserCountMap().getOrDefault(roleId, 0L);
        return ApiResponse.<RoleResponseDTO>builder()
                .status(HttpStatus.OK)
                .message("Role permissions updated successfully")
                .data(mapToDto(saved, userCount))
                .build();
    }

    private Role findOrThrowWithPermissions(Integer roleId) {
        return roleRepository.findByIdWithPermissions(roleId)
                .orElseThrow(() -> new RoleNotFoundException("Role not found with id: " + roleId));
    }

    private Map<Integer, Long> getUserCountMap() {
        Map<Integer, Long> counts = new HashMap<>();
        for (Object[] row : roleRepository.countUsersByRole()) {
            counts.put((Integer) row[0], (Long) row[1]);
        }
        return counts;
    }

    private RoleResponseDTO mapToDto(Role role, long userCount) {
        RoleResponseDTO dto = roleMapper.roleToRoleResponseDto(role);
        dto.setUserCount(userCount);
        if (role.getResourceActions() != null) {
            dto.setPermissions(role.getResourceActions().stream()
                    .map(ra -> ra.getResource().getResourceKey() + ":" + ra.getAction().getActionKey())
                    .distinct()
                    .sorted()
                    .toList());
            dto.setResourceActionIds(role.getResourceActions().stream()
                    .map(ResourceAction::getId)
                    .distinct()
                    .toList());
        } else {
            dto.setPermissions(List.of());
            dto.setResourceActionIds(List.of());
        }
        return dto;
    }

    private String getNormalizedRoleKey(String roleKey) {
        return roleKey == null ? null : roleKey.trim().toUpperCase();
    }
}
