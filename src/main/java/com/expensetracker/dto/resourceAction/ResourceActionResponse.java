package com.expensetracker.dto.resourceAction;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResourceActionResponse {
    private Long id;
    private Long resourceId;
    private String resourceKey;
    private String resourceName;
    private Long actionId;
    private String actionKey;
    private String actionName;
    private String permissionKey;
}
