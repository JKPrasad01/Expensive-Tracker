package com.expensetracker.service.impl;

import com.expensetracker.dto.UserResponse;
import com.expensetracker.dto.UserUpdateRequest;
import com.expensetracker.entity.Role;
import com.expensetracker.entity.User;
import com.expensetracker.exception.RoleNotFoundException;
import com.expensetracker.exception.UserNotFoundException;
import com.expensetracker.repository.RoleRepository;
import com.expensetracker.repository.UserRepository;
import com.expensetracker.security.CustomUserDetails;
import com.expensetracker.security.CustomUserDetailsService;
import com.expensetracker.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final CustomUserDetailsService customUserDetailsService;

    @Override
    @Transactional(readOnly = true)
    public UserResponse getCurrentUserProfile() {
        return mapToResponse(getCurrentUser());
    }

    @Override
    @Transactional
    public UserResponse updateProfile(UserUpdateRequest request) {
        User user = getCurrentUser();
        user.setFullName(request.getFullName().trim());
        user.setPhone(request.getPhone().trim());
        User saved = userRepository.save(user);
        customUserDetailsService.evict(saved.getEmail());
        return mapToResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserResponse> getAllUsers() {
        return userRepository.findAllWithRoles().stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getUserById(Long id) {
        User user = userRepository.findByIdWithRoles(id)
                .orElseThrow(() -> new UserNotFoundException("User not found"));
        return mapToResponse(user);
    }

    @Override
    @Transactional
    public UserResponse updateUserStatus(Long id, boolean active) {
        User currentUser = getCurrentUser();
        if (!active && currentUser.getId() == id) {
            throw new IllegalArgumentException("You cannot deactivate your own account");
        }
        User user = userRepository.findByIdWithRoles(id)
                .orElseThrow(() -> new UserNotFoundException("User not found"));
        user.setActive(active);
        User saved = userRepository.save(user);
        customUserDetailsService.evict(saved.getEmail());
        return mapToResponse(saved);
    }

    @Override
    @Transactional
    public UserResponse updateUserRoles(Long id, List<String> roleKeys) {
        if (roleKeys == null || roleKeys.isEmpty()) {
            throw new IllegalArgumentException("At least one role must be assigned");
        }
        User user = userRepository.findByIdWithRoles(id)
                .orElseThrow(() -> new UserNotFoundException("User not found"));

        List<Role> resolvedRoles = new ArrayList<>();
        for (String key : roleKeys) {
            String normalized = key == null ? "" : key.trim().toUpperCase();
            Role role = roleRepository.findByRoleKey(normalized)
                    .orElseThrow(() -> new RoleNotFoundException("Role not found: " + normalized));
            resolvedRoles.add(role);
        }

        user.setRoles(resolvedRoles);
        User saved = userRepository.save(user);
        customUserDetailsService.evict(saved.getEmail());
        return mapToResponse(saved);
    }

    private User getCurrentUser() {
        CustomUserDetails userDetails = (CustomUserDetails) SecurityContextHolder.getContext()
                .getAuthentication()
                .getPrincipal();
        return userRepository.findByIdWithRoles(userDetails.getUserId())
                .orElseThrow(() -> new UserNotFoundException("User not found"));
    }

    private UserResponse mapToResponse(User user) {
        UserResponse response = new UserResponse();
        response.setId(user.getId());
        response.setFullName(user.getFullName());
        response.setEmail(user.getEmail());
        response.setPhone(user.getPhone());
        response.setActive(user.isActive());

        if (user.getRoles() != null) {
            response.setRoles(user.getRoles().stream()
                    .map(Role::getRoleKey)
                    .toList());
        } else {
            response.setRoles(List.of());
        }
        response.setCreatedAt(user.getCreatedAt());
        return response;
    }
}
