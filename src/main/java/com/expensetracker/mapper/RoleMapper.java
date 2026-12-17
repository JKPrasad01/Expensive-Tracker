package com.expensetracker.mapper;



import com.expensetracker.dto.RoleRequestDTO;
import com.expensetracker.dto.RoleResponseDTO;
import com.expensetracker.entity.Role;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface RoleMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "users", ignore = true)
    @Mapping(target = "resourceActions", ignore = true)
    Role requestDtoToRole(RoleRequestDTO roleRequestDTO);

    RoleRequestDTO roleToRequestDto(Role role);

    @Mapping(target = "userCount", ignore = true)
    @Mapping(target = "permissions", ignore = true)
    @Mapping(target = "resourceActionIds", ignore = true)
    RoleResponseDTO roleToRoleResponseDto(Role role);
}
