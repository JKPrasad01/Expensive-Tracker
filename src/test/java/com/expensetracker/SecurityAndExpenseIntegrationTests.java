package com.expensetracker;

import com.expensetracker.auth.dto.AuthResponse;
import com.expensetracker.auth.dto.LoginRequest;
import com.expensetracker.auth.dto.RegisterRequest;
import com.expensetracker.expense.dto.CategoryCreateRequest;
import com.expensetracker.expense.dto.CategoryResponse;
import com.expensetracker.expense.dto.ExpenseCreateRequest;
import com.expensetracker.expense.dto.ExpenseResponse;
import com.expensetracker.security.JwtService;
import io.jsonwebtoken.Claims;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class SecurityAndExpenseIntegrationTests {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter springSecurityFilterChain;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtService jwtService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters(springSecurityFilterChain)
                .build();
    }

    @Test
    void adminLoginIncludesRolesInJwtAndAllowsAdminEndpoints() throws Exception {
        LoginRequest login = new LoginRequest();
        login.setEmail("admin@expensetracker.com");
        login.setPassword("admin123");

        MvcResult result = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.roles[0]").value("ROLE_ADMIN"))
                .andReturn();

        AuthResponse auth = objectMapper.readValue(result.getResponse().getContentAsString(), AuthResponse.class);
        Claims claims = jwtService.parseClaims(auth.getToken());
        @SuppressWarnings("unchecked")
        List<String> tokenRoles = (List<String>) claims.get("roles");
        assertThat(tokenRoles).contains("ROLE_ADMIN");

        mockMvc.perform(get("/users")
                        .header("Authorization", "Bearer " + auth.getToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        mockMvc.perform(post("/api/actions")
                        .header("Authorization", "Bearer " + auth.getToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actionName\":\"EXPORT\",\"description\":\"Export records\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.actionKey").value("EXPORT"));
    }

    @Test
    void registerMeLogoutAndRbacFlow() throws Exception {
        RegisterRequest register = RegisterRequest.builder()
                .fullName("Jane Tester")
                .email("jane.tester@example.com")
                .password("StrongPass1!")
                .phone("5551234567")
                .build();

        MvcResult regResult = mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.roles[0]").value("ROLE_USER"))
                .andReturn();

        AuthResponse auth = objectMapper.readValue(regResult.getResponse().getContentAsString(), AuthResponse.class);
        String token = auth.getToken();

        // /auth/me must authenticate via JwtFilter
        mockMvc.perform(get("/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("jane.tester@example.com"));

        // Duplicate email must return 409 Conflict
        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isConflict());

        // Standard user must be forbidden from admin endpoints
        mockMvc.perform(get("/users")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

        // Logout revokes token jti
        mockMvc.perform(post("/auth/logout")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unauthenticatedRequestsReturn401() throws Exception {
        mockMvc.perform(get("/expenses"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/auth/me")
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expenseOwnershipIsolationPreventsIdor() throws Exception {
        AuthResponse owner = registerUser("Owner User", "owner.user@example.com", "5552223344");
        AuthResponse intruder = registerUser("Intruder User", "intruder.user@example.com", "5553334455");

        CategoryCreateRequest catReq = new CategoryCreateRequest();
        catReq.setName("Owner Only Cat");
        catReq.setDescription("Private category");

        MvcResult catResult = mockMvc.perform(post("/categories")
                        .header("Authorization", "Bearer " + owner.getToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(catReq)))
                .andExpect(status().isCreated())
                .andReturn();
        CategoryResponse category = objectMapper.readValue(catResult.getResponse().getContentAsString(), CategoryResponse.class);

        ExpenseCreateRequest expReq = new ExpenseCreateRequest();
        expReq.setTitle("Private Expense");
        expReq.setAmount(new BigDecimal("99.50"));
        expReq.setCategoryId(category.getId());
        expReq.setExpenseDate(LocalDate.now());
        expReq.setDescription("Confidential");

        MvcResult expResult = mockMvc.perform(post("/expenses")
                        .header("Authorization", "Bearer " + owner.getToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(expReq)))
                .andExpect(status().isCreated())
                .andReturn();
        ExpenseResponse expense = objectMapper.readValue(expResult.getResponse().getContentAsString(), ExpenseResponse.class);

        // Intruder cannot read, update, or delete owner's expense
        mockMvc.perform(get("/expenses/" + expense.getId())
                        .header("Authorization", "Bearer " + intruder.getToken()))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/expenses/" + expense.getId())
                        .header("Authorization", "Bearer " + intruder.getToken()))
                .andExpect(status().isForbidden());

        // Intruder's /expenses/my must not include owner's expense
        mockMvc.perform(get("/expenses/my")
                        .header("Authorization", "Bearer " + intruder.getToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // Summary endpoint returns live computed totals
        mockMvc.perform(get("/expenses/summary")
                        .header("Authorization", "Bearer " + owner.getToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expenseCount").value(1))
                .andExpect(jsonPath("$.monthlyTrend.length()").value(6));

        // Mail alert preferences, test alert, digest, and audit log
        mockMvc.perform(put("/api/alerts/preferences")
                        .header("Authorization", "Bearer " + owner.getToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"emailNotificationsEnabled\":true,\"highExpenseAlertEnabled\":true,\"alertThreshold\":50.00,\"weeklyDigestEnabled\":true,\"alertEmail\":\"alerts@example.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alertEmail").value("alerts@example.com"))
                .andExpect(jsonPath("$.weeklyDigestEnabled").value(true));

        mockMvc.perform(post("/api/alerts/test")
                        .header("Authorization", "Bearer " + owner.getToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alertType").value("TEST_ALERT"))
                .andExpect(jsonPath("$.recipientEmail").value("alerts@example.com"));

        mockMvc.perform(post("/api/alerts/digest")
                        .header("Authorization", "Bearer " + owner.getToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alertType").value("WEEKLY_DIGEST"));

        mockMvc.perform(get("/api/alerts/logs")
                        .header("Authorization", "Bearer " + owner.getToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.alertType == 'TEST_ALERT')]").isNotEmpty())
                .andExpect(jsonPath("$[?(@.alertType == 'WEEKLY_DIGEST')]").isNotEmpty());

        // In-app & push notification configuration, test push, read/delete & IDOR isolation
        mockMvc.perform(put("/api/alerts/preferences")
                        .header("Authorization", "Bearer " + owner.getToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"emailNotificationsEnabled\":true,\"highExpenseAlertEnabled\":true,\"alertThreshold\":50.00,\"weeklyDigestEnabled\":true,\"alertEmail\":\"alerts@example.com\",\"inAppNotificationsEnabled\":true,\"pushNotificationsEnabled\":true,\"notifyOnExpenseCreate\":true,\"notifyOnExpenseUpdate\":true,\"notifyOnHighExpense\":true,\"digestNotificationEnabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inAppNotificationsEnabled").value(true))
                .andExpect(jsonPath("$.pushNotificationsEnabled").value(true))
                .andExpect(jsonPath("$.notifyOnExpenseUpdate").value(true));

        MvcResult pushRes = mockMvc.perform(post("/api/notifications/test-push")
                        .header("Authorization", "Bearer " + owner.getToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alertType").value("TEST_PUSH"))
                .andExpect(jsonPath("$.read").value(false))
                .andReturn();

        Long notifId = objectMapper.readTree(pushRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(get("/api/notifications/unread-count")
                        .header("Authorization", "Bearer " + owner.getToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));

        // Intruder cannot mark owner's notification as read
        mockMvc.perform(patch("/api/notifications/" + notifId + "/read")
                        .header("Authorization", "Bearer " + intruder.getToken()))
                .andExpect(status().isNotFound());

        mockMvc.perform(patch("/api/notifications/" + notifId + "/read")
                        .header("Authorization", "Bearer " + owner.getToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true));

        // Browser push subscription registration and removal
        MvcResult subRes = mockMvc.perform(post("/api/notifications/push-subscriptions")
                        .header("Authorization", "Bearer " + owner.getToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deviceName\":\"Chrome Desktop\",\"endpoint\":\"browser-local://chrome-test-1\",\"userAgent\":\"TestAgent\",\"permissionState\":\"granted\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deviceName").value("Chrome Desktop"))
                .andReturn();

        Long subId = objectMapper.readTree(subRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(get("/api/notifications/push-subscriptions")
                        .header("Authorization", "Bearer " + owner.getToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(delete("/api/notifications/push-subscriptions/" + subId)
                        .header("Authorization", "Bearer " + owner.getToken()))
                .andExpect(status().isNoContent());
    }

    private AuthResponse registerUser(String name, String email, String phone) throws Exception {
        RegisterRequest req = RegisterRequest.builder()
                .fullName(name)
                .email(email)
                .password("StrongPass1!")
                .phone(phone)
                .build();
        MvcResult res = mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readValue(res.getResponse().getContentAsString(), AuthResponse.class);
    }
}
