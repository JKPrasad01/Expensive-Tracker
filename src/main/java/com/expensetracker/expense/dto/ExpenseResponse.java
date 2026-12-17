package com.expensetracker.expense.dto;

import lombok.Data;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Data
public class ExpenseResponse {
    private Long id;
    private String title;
    private BigDecimal amount;
    private LocalDate expenseDate;
    private String description;
    private Integer categoryId;
    private String categoryName;
    private Long userId;
    private String userFullName;
    private Instant createdAt;
}
