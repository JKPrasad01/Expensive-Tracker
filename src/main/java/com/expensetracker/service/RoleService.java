package com.expensetracker.service;

import com.expensetracker.dto.ApiResponse;
import com.expensetracker.dto.RoleRequestDTO;
import com.expensetracker.dto.RoleResponseDTO;

import java.util.List;

public interface RoleService {

    ApiResponse<RoleResponseDTO> createRole(RoleRequestDTO roleRequestDTO);
    ApiResponse<RoleResponseDTO> getRole(Integer roleId);
    ApiResponse<List<RoleResponseDTO>> getAllRoles();
    ApiResponse<RoleResponseDTO> updateRole(Integer roleId, RoleRequestDTO roleRequestDTO);
    ApiResponse<Void> deleteRole(Integer roleId);
    ApiResponse<RoleResponseDTO> assignPermissions(Integer roleId, List<Long> resourceActionIds);
}
