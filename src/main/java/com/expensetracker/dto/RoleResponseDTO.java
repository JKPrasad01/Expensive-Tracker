package com.expensetracker.dto;

import lombok.Data;

import java.util.List;

@Data
public class RoleResponseDTO {
    private Integer id;
    private String roleKey;
    private String description;
    private long userCount;
    private List<String> permissions;
    private List<Long> resourceActionIds;
}
