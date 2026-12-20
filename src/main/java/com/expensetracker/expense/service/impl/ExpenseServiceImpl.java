package com.expensetracker.expense.service.impl;

import com.expensetracker.entity.User;
import com.expensetracker.exception.CategoryNotFoundException;
import com.expensetracker.exception.ExpenseNotFoundException;
import com.expensetracker.exception.UserNotFoundException;
import com.expensetracker.expense.dto.ExpenseCreateRequest;
import com.expensetracker.expense.dto.ExpenseResponse;
import com.expensetracker.expense.dto.ExpenseSummaryResponse;
import com.expensetracker.expense.entity.Category;
import com.expensetracker.expense.entity.Expense;
import com.expensetracker.expense.repository.CategoryRepository;
import com.expensetracker.expense.repository.ExpenseRepository;
import com.expensetracker.expense.service.ExpenseService;
import com.expensetracker.notification.dto.ExpenseAlertPayload;
import com.expensetracker.notification.service.MailAlertService;
import com.expensetracker.repository.UserRepository;
import com.expensetracker.security.CustomUserDetails;
import com.expensetracker.security.SecurityConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ExpenseServiceImpl implements ExpenseService {
    private static final DateTimeFormatter MONTH_LABEL_FORMAT = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);

    private final ExpenseRepository expenseRepository;
    private final CategoryRepository categoryRepository;
    private final UserRepository userRepository;
    private final MailAlertService mailAlertService;

    @Override
    @Transactional
    public ExpenseResponse create(ExpenseCreateRequest request) {
        User user = getCurrentUser();
        Category category = resolveAccessibleCategory(request.getCategoryId(), user);

        Expense expense = new Expense();
        expense.setTitle(request.getTitle().trim());
        expense.setAmount(request.getAmount());
        expense.setExpenseDate(request.getExpenseDate());
        expense.setDescription(request.getDescription());
        expense.setCategory(category);
        expense.setUser(user);

        Expense saved = expenseRepository.save(expense);
        mailAlertService.sendExpenseCreatedAlert(buildAlertPayload(user, saved, category, false));
        return mapToResponse(saved);
    }

    @Override
    @Transactional
    public ExpenseResponse update(Long id, ExpenseCreateRequest request) {
        User user = getCurrentUser();
        Expense expense = expenseRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new ExpenseNotFoundException("Expense not found"));

        enforceOwnershipOrAdmin(expense.getUser().getId(), user);
        Category category = resolveAccessibleCategory(request.getCategoryId(), user);

        expense.setTitle(request.getTitle().trim());
        expense.setAmount(request.getAmount());
        expense.setExpenseDate(request.getExpenseDate());
        expense.setDescription(request.getDescription());
        expense.setCategory(category);

        Expense saved = expenseRepository.save(expense);
        mailAlertService.sendExpenseCreatedAlert(buildAlertPayload(user, saved, category, true));
        return mapToResponse(saved);
    }

    private ExpenseAlertPayload buildAlertPayload(User user, Expense saved, Category category, boolean updated) {
        return new ExpenseAlertPayload(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                saved.getTitle(),
                saved.getAmount(),
                category.getName(),
                saved.getExpenseDate(),
                updated
        );
    }

    @Override
    @Transactional
    public void delete(Long id) {
        User user = getCurrentUser();
        Expense expense = expenseRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new ExpenseNotFoundException("Expense not found"));

        enforceOwnershipOrAdmin(expense.getUser().getId(), user);
        expenseRepository.delete(expense);
    }

    @Override
    @Transactional(readOnly = true)
    public ExpenseResponse getById(Long id) {
        User user = getCurrentUser();
        Expense expense = expenseRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new ExpenseNotFoundException("Expense not found"));

        enforceOwnershipOrAdmin(expense.getUser().getId(), user);
        return mapToResponse(expense);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExpenseResponse> getAll() {
        User user = getCurrentUser();
        List<Expense> expenses = isAdmin()
                ? expenseRepository.findAllWithDetails()
                : expenseRepository.findAllByUserIdWithDetails(user.getId());
        return expenses.stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExpenseResponse> getMyExpenses() {
        User user = getCurrentUser();
        return expenseRepository.findAllByUserIdWithDetails(user.getId()).stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ExpenseSummaryResponse getSummary(String scope) {
        User user = getCurrentUser();
        boolean orgScope = "all".equalsIgnoreCase(scope) && isAdmin();

        List<Expense> expenses = orgScope
                ? expenseRepository.findAllWithDetails()
                : expenseRepository.findAllByUserIdWithDetails(user.getId());

        long categoryCount = orgScope
                ? categoryRepository.count()
                : categoryRepository.findAccessibleByUserIdWithUser(user.getId()).size();

        BigDecimal totalAmount = expenses.stream()
                .map(Expense::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        YearMonth currentMonth = YearMonth.now();
        Map<YearMonth, BigDecimal> monthBuckets = new LinkedHashMap<>();
        for (int i = 5; i >= 0; i--) {
            monthBuckets.put(currentMonth.minusMonths(i), BigDecimal.ZERO);
        }
        for (Expense expense : expenses) {
            if (expense.getExpenseDate() != null) {
                YearMonth ym = YearMonth.from(expense.getExpenseDate());
                if (monthBuckets.containsKey(ym)) {
                    monthBuckets.put(ym, monthBuckets.get(ym).add(expense.getAmount()));
                }
            }
        }
        List<ExpenseSummaryResponse.MonthlyTrendItem> monthlyTrend = monthBuckets.entrySet().stream()
                .map(entry -> ExpenseSummaryResponse.MonthlyTrendItem.builder()
                        .month(entry.getKey().format(MONTH_LABEL_FORMAT))
                        .amount(entry.getValue())
                        .build())
                .toList();

        Map<String, BigDecimal> categoryTotals = new LinkedHashMap<>();
        for (Expense expense : expenses) {
            String catName = expense.getCategory() != null ? expense.getCategory().getName() : "Uncategorized";
            categoryTotals.merge(catName, expense.getAmount(), BigDecimal::add);
        }

        List<ExpenseSummaryResponse.CategoryBreakdownItem> categoryBreakdown = new ArrayList<>();
        categoryTotals.entrySet().stream()
                .sorted(Map.Entry.<String, BigDecimal>comparingByValue().reversed())
                .forEach(entry -> {
                    double pct = totalAmount.compareTo(BigDecimal.ZERO) > 0
                            ? entry.getValue()
                                .multiply(BigDecimal.valueOf(100))
                                .divide(totalAmount, 1, RoundingMode.HALF_UP)
                                .doubleValue()
                            : 0.0;
                    categoryBreakdown.add(ExpenseSummaryResponse.CategoryBreakdownItem.builder()
                            .categoryName(entry.getKey())
                            .amount(entry.getValue())
                            .percentage(pct)
                            .build());
                });

        return ExpenseSummaryResponse.builder()
                .totalAmount(totalAmount)
                .expenseCount(expenses.size())
                .categoryCount(categoryCount)
                .monthlyTrend(monthlyTrend)
                .categoryBreakdown(categoryBreakdown)
                .build();
    }

    private Category resolveAccessibleCategory(Integer categoryId, User currentUser) {
        Category category = categoryRepository.findByIdWithUser(categoryId)
                .orElseThrow(() -> new CategoryNotFoundException("Category not found"));
        if (!category.isGlobalCategory()) {
            enforceOwnershipOrAdmin(category.getUser().getId(), currentUser);
        }
        return category;
    }

    private void enforceOwnershipOrAdmin(Long ownerId, User currentUser) {
        if (!isAdmin() && !ownerId.equals(currentUser.getId())) {
            throw new AccessDeniedException("You do not have permission to access this resource");
        }
    }

    private boolean isAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> SecurityConstants.ROLE_ADMIN.equals(a.getAuthority()));
    }

    private User getCurrentUser() {
        CustomUserDetails userDetails = (CustomUserDetails) SecurityContextHolder.getContext()
                .getAuthentication()
                .getPrincipal();
        return userRepository.findById(userDetails.getUserId())
                .orElseThrow(() -> new UserNotFoundException("User not found"));
    }

    private ExpenseResponse mapToResponse(Expense expense) {
        ExpenseResponse response = new ExpenseResponse();
        response.setId(expense.getId());
        response.setTitle(expense.getTitle());
        response.setAmount(expense.getAmount());
        response.setExpenseDate(expense.getExpenseDate());
        response.setDescription(expense.getDescription());
        response.setCategoryId(expense.getCategory().getId());
        response.setCategoryName(expense.getCategory().getName());
        response.setUserId(expense.getUser().getId());
        response.setUserFullName(expense.getUser().getFullName());
        response.setCreatedAt(expense.getCreatedAt());
        return response;
    }
}
