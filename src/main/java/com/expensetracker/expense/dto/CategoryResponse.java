package com.expensetracker.expense.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import java.time.Instant;

@Data
public class CategoryResponse {
    private Integer id;
    private String name;
    private String description;
    private Long userId;
    private String userFullName;
    @JsonProperty("isGlobal")
    private boolean global;
    private Instant createdAt;
}
