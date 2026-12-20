package com.expensetracker.config;

import com.expensetracker.entity.*;
import com.expensetracker.enums.ResourceType;
import com.expensetracker.expense.entity.Category;
import com.expensetracker.expense.entity.Expense;
import com.expensetracker.expense.repository.CategoryRepository;
import com.expensetracker.expense.repository.ExpenseRepository;
import com.expensetracker.repository.*;
import com.expensetracker.security.SecurityConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class DataInitializer implements CommandLineRunner {

    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final ResourceRepository resourceRepository;
    private final ActionRepository actionRepository;
    private final ResourceActionRepository resourceActionRepository;
    private final CategoryRepository categoryRepository;
    private final ExpenseRepository expenseRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(String... args) {
        seedRole(SecurityConstants.ROLE_USER, "Standard user with access to own expenses and categories");
        seedRole(SecurityConstants.ROLE_ADMIN, "Administrator with full system and RBAC management access");

        seedActions();
        seedResources();

        List<ResourceAction> allActions = seedResourceActions();
        assignDefaultRolePermissions(allActions);

        User adminUser = seedAdminUser();
        User demoUser = seedDemoUser();
        seedDemoDataIfEmpty(adminUser, demoUser);
        ensureSharedDefaultCategoriesAndDeduplicate(adminUser);
    }

    private void seedRole(String roleKey, String description) {
        if (!roleRepository.existsByRoleKey(roleKey)) {
            roleRepository.save(Role.builder()
                    .roleKey(roleKey)
                    .description(description)
                    .build());
        }
    }

    private void seedActions() {
        String[] actions = {"CREATE", "READ", "UPDATE", "DELETE"};
        for (String actionKey : actions) {
            if (!actionRepository.existsByActionKeyIgnoreCase(actionKey)) {
                actionRepository.save(new Action(actionKey, actionKey, actionKey + " action"));
            }
        }
    }

    private void seedResources() {
        String[][] resources = {
                {"EXPENSE", "/expenses", "1"},
                {"CATEGORY", "/categories", "2"},
                {"USER", "/users", "3"},
                {"ROLE", "/api/role", "4"},
                {"RESOURCE", "/api/v1/resources", "5"},
                {"ACTION", "/api/actions", "6"}
        };
        for (String[] res : resources) {
            if (!resourceRepository.existsByResourceKeyEqualsIgnoreCase(res[0])) {
                Resource resource = new Resource();
                resource.setResourceName(res[0]);
                resource.initiateKey(res[0]);
                resource.setPath(res[1]);
                resource.setDisplayOrder(Integer.parseInt(res[2]));
                resource.setResourceType(ResourceType.MENU);
                resourceRepository.save(resource);
            }
        }
    }

    private List<ResourceAction> seedResourceActions() {
        List<ResourceAction> allActions = new ArrayList<>();
        String[] resources = {"EXPENSE", "CATEGORY", "USER", "ROLE", "RESOURCE", "ACTION"};
        String[] actions = {"CREATE", "READ", "UPDATE", "DELETE"};

        for (String res : resources) {
            Resource resource = resourceRepository.findByResourceKeyEqualsIgnoreCase(res).orElseThrow();
            for (String act : actions) {
                Action action = actionRepository.findByActionKeyEqualsIgnoreCase(act).orElseThrow();
                ResourceAction resourceAction = resourceActionRepository
                        .findByResource_ResourceKeyAndAction_ActionKey(res, act)
                        .orElseGet(() -> {
                            ResourceAction ra = new ResourceAction();
                            ra.setResource(resource);
                            ra.setAction(action);
                            return resourceActionRepository.save(ra);
                        });
                allActions.add(resourceAction);
            }
        }
        return allActions;
    }

    private void assignDefaultRolePermissions(List<ResourceAction> allActions) {
        Role adminRole = roleRepository.findByRoleKey(SecurityConstants.ROLE_ADMIN)
                .orElseThrow(() -> new RuntimeException("Admin role not found"));
        if (adminRole.getResourceActions() == null || adminRole.getResourceActions().isEmpty()) {
            adminRole.setResourceActions(new ArrayList<>(allActions));
            roleRepository.save(adminRole);
        }

        Role userRole = roleRepository.findByRoleKey(SecurityConstants.ROLE_USER)
                .orElseThrow(() -> new RuntimeException("User role not found"));
        if (userRole.getResourceActions() == null || userRole.getResourceActions().isEmpty()) {
            List<ResourceAction> userPermissions = allActions.stream()
                    .filter(ra -> {
                        String rk = ra.getResource().getResourceKey();
                        return "EXPENSE".equals(rk) || "CATEGORY".equals(rk);
                    })
                    .toList();
            userRole.setResourceActions(new ArrayList<>(userPermissions));
            roleRepository.save(userRole);
        }
    }

    private User seedAdminUser() {
        String adminEmail = "admin@expensetracker.com";
        return userRepository.findByEmail(adminEmail).orElseGet(() -> {
            Role adminRole = roleRepository.findByRoleKey(SecurityConstants.ROLE_ADMIN)
                    .orElseThrow(() -> new RuntimeException("Admin role not found"));
            User adminUser = new User();
            adminUser.setFullName("System Admin");
            adminUser.setEmail(adminEmail);
            adminUser.setPassword(passwordEncoder.encode("admin123"));
            adminUser.setPhone("1234567890");
            adminUser.setActive(true);
            adminUser.setRoles(new ArrayList<>(List.of(adminRole)));
            return userRepository.save(adminUser);
        });
    }

    private User seedDemoUser() {
        String userEmail = "user@expensetracker.com";
        return userRepository.findByEmail(userEmail).orElseGet(() -> {
            Role userRole = roleRepository.findByRoleKey(SecurityConstants.ROLE_USER)
                    .orElseThrow(() -> new RuntimeException("User role not found"));
            User demoUser = new User();
            demoUser.setFullName("Alex Morgan");
            demoUser.setEmail(userEmail);
            demoUser.setPassword(passwordEncoder.encode("User@1234"));
            demoUser.setPhone("9876543210");
            demoUser.setActive(true);
            demoUser.setRoles(new ArrayList<>(List.of(userRole)));
            return userRepository.save(demoUser);
        });
    }

    private void seedDemoDataIfEmpty(User adminUser, User demoUser) {
        if (categoryRepository.count() > 0 || expenseRepository.count() > 0) {
            return;
        }

        Category adminTravel = createCategory("Travel", "Flights, hotels, and transit", adminUser);
        Category adminInfra = createCategory("Infrastructure", "Cloud hosting and servers", adminUser);
        Category adminSoftware = createCategory("Software & Tools", "SaaS subscriptions", adminUser);

        Category userFood = createCategory("Food & Dining", "Meals and coffee", demoUser);
        Category userTravel = createCategory("Travel", "Commute and rideshare", demoUser);
        Category userUtilities = createCategory("Utilities", "Internet and phone bills", demoUser);

        LocalDate today = LocalDate.now();
        saveExpense("AWS Production Cluster", new BigDecimal("420.00"), today.minusMonths(5).withDayOfMonth(12), "Monthly cloud infrastructure", adminInfra, adminUser);
        saveExpense("JetBrains & GitHub Team", new BigDecimal("185.50"), today.minusMonths(4).withDayOfMonth(8), "Developer tooling licenses", adminSoftware, adminUser);
        saveExpense("Q3 Tech Summit Flight", new BigDecimal("540.00"), today.minusMonths(3).withDayOfMonth(19), "Round-trip conference flight", adminTravel, adminUser);
        saveExpense("Cloud Database Backup", new BigDecimal("210.00"), today.minusMonths(2).withDayOfMonth(14), "Managed MySQL snapshots", adminInfra, adminUser);
        saveExpense("Hotel Stay - Client Review", new BigDecimal("380.00"), today.minusMonths(1).withDayOfMonth(22), "2-night business stay", adminTravel, adminUser);
        saveExpense("Monitoring & APM Suite", new BigDecimal("149.00"), today.minusDays(4), "Observability subscription", adminSoftware, adminUser);

        saveExpense("Client Lunch - Acme Corp", new BigDecimal("84.50"), today.minusMonths(2).withDayOfMonth(10), "Lunch meeting", userFood, demoUser);
        saveExpense("Fiber Internet Bill", new BigDecimal("65.00"), today.minusMonths(1).withDayOfMonth(5), "Home office internet", userUtilities, demoUser);
        saveExpense("Airport Cab", new BigDecimal("42.00"), today.minusDays(7), "Airport transfer", userTravel, demoUser);
        saveExpense("Team Coffee & Snacks", new BigDecimal("28.75"), today.minusDays(2), "Sprint planning snacks", userFood, demoUser);
    }

    private void ensureSharedDefaultCategoriesAndDeduplicate(User adminUser) {
        List<String[]> defaults = List.of(
                new String[]{"Food & Dining", "Meals, groceries, and team lunches"},
                new String[]{"Travel", "Flights, hotels, and local transit"},
                new String[]{"Utilities", "Internet, phone, and office utilities"},
                new String[]{"Software & Tools", "SaaS subscriptions and licenses"}
        );

        int mergedCount = 0;
        for (String[] entry : defaults) {
            String name = entry[0];
            String description = entry[1];
            List<Category> matches = categoryRepository.findAllByNameIgnoreCaseWithUser(name);

            if (matches.isEmpty()) {
                createGlobalCategory(name, description, adminUser);
                continue;
            }

            // Prefer an already-global row, then admin-owned row, else oldest row
            Category canonical = matches.stream()
                    .filter(Category::isGlobalCategory)
                    .findFirst()
                    .or(() -> matches.stream()
                            .filter(c -> c.getUser() != null && c.getUser().getId() == adminUser.getId())
                            .findFirst())
                    .orElse(matches.get(0));

            for (Category duplicate : matches) {
                if (!duplicate.getId().equals(canonical.getId())) {
                    expenseRepository.reassignCategory(duplicate.getId(), canonical);
                    categoryRepository.delete(duplicate);
                    mergedCount++;
                }
            }
            categoryRepository.flush();

            boolean changed = false;
            if (!canonical.isGlobalCategory()) {
                canonical.setIsGlobal(true);
                changed = true;
            }
            if (canonical.getUser() == null || canonical.getUser().getId() != adminUser.getId()) {
                canonical.setUser(adminUser);
                changed = true;
            }
            if (changed) {
                categoryRepository.save(canonical);
            }
        }

        if (mergedCount > 0) {
            log.info("Merged and removed {} duplicate default category row(s) into shared global categories.", mergedCount);
        }
    }

    private Category createGlobalCategory(String name, String description, User owner) {
        Category category = new Category();
        category.setName(name);
        category.setDescription(description);
        category.setIsGlobal(true);
        category.setUser(owner);
        return categoryRepository.save(category);
    }

    private Category createCategory(String name, String description, User owner) {
        Category category = new Category();
        category.setName(name);
        category.setDescription(description);
        category.setUser(owner);
        return categoryRepository.save(category);
    }

    private void saveExpense(String title, BigDecimal amount, LocalDate date, String description, Category category, User owner) {
        Expense expense = new Expense();
        expense.setTitle(title);
        expense.setAmount(amount);
        expense.setExpenseDate(date);
        expense.setDescription(description);
        expense.setCategory(category);
        expense.setUser(owner);
        expenseRepository.save(expense);
    }
}
