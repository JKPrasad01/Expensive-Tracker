package com.expensetracker.service;

import com.expensetracker.dto.UserResponse;
import com.expensetracker.dto.UserUpdateRequest;

import java.util.List;

public interface UserService {
    UserResponse getCurrentUserProfile();
    UserResponse updateProfile(UserUpdateRequest request);
    List<UserResponse> getAllUsers();
    UserResponse getUserById(Long id);
    UserResponse updateUserStatus(Long id, boolean active);
    UserResponse updateUserRoles(Long id, List<String> roleKeys);
}
