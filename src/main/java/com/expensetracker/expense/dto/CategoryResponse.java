package com.expensetracker.expense.dto;

import lombok.Data;
import java.time.Instant;

@Data
public class CategoryResponse {
    private Integer id;
    private String name;
    private String description;
    private Long userId;
    private String userFullName;
    private Instant createdAt;
}
