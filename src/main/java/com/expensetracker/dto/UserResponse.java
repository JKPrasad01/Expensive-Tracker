package com.expensetracker.dto;

import lombok.Data;
import java.time.Instant;
import java.util.List;

@Data
public class UserResponse {
    private Long id;
    private String fullName;
    private String email;
    private String phone;
    private boolean isActive;
    private List<String> roles;
    private Instant createdAt;
}
