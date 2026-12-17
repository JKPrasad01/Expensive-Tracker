package com.expensetracker.dto.resource;


import com.expensetracker.enums.ResourceType;
import lombok.Data;

@Data
public class ResourceCreateResponse {
    private Long id;
    private String resourceName;
    private String resourceKey;
    private Long parentId;
    private Integer displayOrder;
    private ResourceType resourceType;
    private String path;
    private boolean active;
}
