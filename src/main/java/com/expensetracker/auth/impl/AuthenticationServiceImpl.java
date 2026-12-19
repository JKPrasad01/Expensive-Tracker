package com.expensetracker.auth.impl;

import com.expensetracker.auth.AuthenticationService;
import com.expensetracker.auth.dto.AuthResponse;
import com.expensetracker.auth.dto.LoginRequest;
import com.expensetracker.auth.dto.RegisterRequest;
import com.expensetracker.auth.dto.UpdateProfileRequest;
import com.expensetracker.auth.dto.UserProfileResponse;
import com.expensetracker.entity.Role;
import com.expensetracker.entity.User;
import com.expensetracker.exception.RoleNotFoundException;
import com.expensetracker.exception.UserAlreadyExistsException;
import com.expensetracker.exception.UserNotFoundException;
import com.expensetracker.expense.entity.Category;
import com.expensetracker.expense.repository.CategoryRepository;
import com.expensetracker.repository.RoleRepository;
import com.expensetracker.repository.UserRepository;
import com.expensetracker.security.CustomUserDetails;
import com.expensetracker.security.CustomUserDetailsService;
import com.expensetracker.security.JwtService;
import com.expensetracker.security.SecurityConstants;
import com.expensetracker.security.TokenDenylistService;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AuthenticationServiceImpl implements AuthenticationService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final CategoryRepository categoryRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final TokenDenylistService tokenDenylistService;
    private final CustomUserDetailsService customUserDetailsService;

    @Override
    @Transactional
    public AuthResponse register(RegisterRequest request) {

        String normalizedEmail = normalizeEmail(request.getEmail());

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new UserAlreadyExistsException("Email already exists.");
        }

        if (userRepository.existsByPhone(request.getPhone())) {
            throw new UserAlreadyExistsException("Phone number already exists.");
        }

        Role userRole = roleRepository.findByRoleKey(SecurityConstants.ROLE_USER)
                .orElseThrow(() ->
                        new RoleNotFoundException(
                                SecurityConstants.ROLE_USER + " role is not seeded"));

        User user = User.builder()
                .fullName(request.getFullName())
                .email(normalizedEmail)
                .password(passwordEncoder.encode(request.getPassword()))
                .phone(request.getPhone())
                .isActive(true)
                .roles(List.of(userRole))
                .build();

        User savedUser;
        try {
            savedUser = userRepository.save(user);
        } catch (DataIntegrityViolationException ex) {
            throw new UserAlreadyExistsException(
                    "Email or phone number already exists.");
        }

        seedStarterCategories(savedUser);

        return toAuthResponse(savedUser);
    }

    private void seedStarterCategories(User user) {
        List<String[]> defaults = List.of(
                new String[]{"Food & Dining", "Meals, groceries, and team lunches"},
                new String[]{"Travel", "Flights, hotels, and local transit"},
                new String[]{"Utilities", "Internet, phone, and office utilities"},
                new String[]{"Software & Tools", "SaaS subscriptions and licenses"}
        );
        List<Category> starterCategories = defaults.stream().map(entry -> {
            Category category = new Category();
            category.setName(entry[0]);
            category.setDescription(entry[1]);
            category.setUser(user);
            return category;
        }).toList();
        categoryRepository.saveAll(starterCategories);
    }

    @Override
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {

        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        normalizeEmail(request.getEmail()),
                        request.getPassword()));

        CustomUserDetails principal =
                (CustomUserDetails) authentication.getPrincipal();

        User user = findUserOrThrow(principal.getUserId());
        List<String> roles = extractRoles(user);
        List<String> permissions = extractPermissions(user);

        return AuthResponse.builder()
                .token(jwtService.generateToken(
                        principal.getUsername(),
                        principal.getUserId(),
                        roles))
                .tokenType(SecurityConstants.BEARER_PREFIX.trim())
                .expiresInMs(jwtService.getExpirationMs())
                .userId(principal.getUserId())
                .fullName(principal.getFullName())
                .email(principal.getUsername())
                .roles(roles)
                .permissions(permissions)
                .build();
    }

    @Override
    public void logout(String token) {

        Claims claims;
        try {
            claims = jwtService.parseClaims(token);
        } catch (Exception ex) {
            throw new BadCredentialsException("Invalid or expired token");
        }

        long remainingMs = claims.getExpiration().getTime()
                - System.currentTimeMillis();

        tokenDenylistService.deny(
                jwtService.extractJti(claims),
                Duration.ofMillis(Math.max(remainingMs, 0)));
    }

    @Override
    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(Long userId) {

        return toProfileResponse(findUserOrThrow(userId));
    }

    @Override
    @Transactional
    public UserProfileResponse updateProfile(Long userId, UpdateProfileRequest request) {

        User user = findUserOrThrow(userId);

        if (request.getFullName() != null && !request.getFullName().isBlank()) {
            user.setFullName(request.getFullName());
        }

        if (request.getPhone() != null && !request.getPhone().isBlank()) {
            user.setPhone(request.getPhone());
        }

        if (request.getNewPassword() != null && !request.getNewPassword().isBlank()) {

            if (!passwordEncoder.matches(
                    request.getCurrentPassword(),
                    user.getPassword())) {

                throw new BadCredentialsException("Current password is incorrect");
            }

            user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        }

        User savedUser;
        try {
            savedUser = userRepository.save(user);
        } catch (DataIntegrityViolationException ex) {
            throw new UserAlreadyExistsException("Phone number already exists.");
        }
        customUserDetailsService.evict(savedUser.getEmail());

        return toProfileResponse(savedUser);
    }

    @Override
    @Transactional
    public void resetPassword(String email, String newPassword) {
        String normalizedEmail = normalizeEmail(email);
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new UserNotFoundException("No account found for that email address."));
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        customUserDetailsService.evict(user.getEmail());
    }

    @Override
    @Transactional(readOnly = true)
    public void validateRegistrationAvailability(String email, String phone) {
        String normalizedEmail = normalizeEmail(email);
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new UserAlreadyExistsException("Email already exists.");
        }
        if (phone != null && !phone.isBlank() && userRepository.existsByPhone(phone.trim())) {
            throw new UserAlreadyExistsException("Phone number already exists.");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Optional<User> findActiveUserByEmail(String email) {
        return userRepository.findByEmail(normalizeEmail(email))
                .filter(User::isActive);
    }

    private User findUserOrThrow(Long userId) {

        return userRepository.findById(userId)
                .orElseThrow(() ->
                        new UserNotFoundException("User not found with id: " + userId));
    }

    private AuthResponse toAuthResponse(User user) {
        List<String> roles = extractRoles(user);
        List<String> permissions = extractPermissions(user);

        return AuthResponse.builder()
                .token(jwtService.generateToken(user.getEmail(), user.getId(), roles))
                .tokenType(SecurityConstants.BEARER_PREFIX.trim())
                .expiresInMs(jwtService.getExpirationMs())
                .userId(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .roles(roles)
                .permissions(permissions)
                .build();
    }

    private UserProfileResponse toProfileResponse(User user) {
        List<String> roles = extractRoles(user);
        List<String> permissions = extractPermissions(user);

        return UserProfileResponse.builder()
                .id(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .phone(user.getPhone())
                .active(user.isActive())
                .roles(roles)
                .permissions(permissions)
                .build();
    }

    private List<String> extractRoles(User user) {
        if (user.getRoles() == null) {
            return List.of();
        }
        return user.getRoles().stream()
                .map(Role::getRoleKey)
                .distinct()
                .toList();
    }

    private List<String> extractPermissions(User user) {
        if (user.getRoles() == null) {
            return List.of();
        }
        return user.getRoles().stream()
                .filter(role -> role.getResourceActions() != null)
                .flatMap(role -> role.getResourceActions().stream())
                .map(ra -> ra.getResource().getResourceKey() + ":" + ra.getAction().getActionKey())
                .distinct()
                .toList();
    }

    private String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase();
    }
}
