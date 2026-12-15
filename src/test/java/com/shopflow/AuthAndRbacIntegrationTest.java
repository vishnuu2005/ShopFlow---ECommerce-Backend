package com.shopflow;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopflow.dto.auth.LoginRequest;
import com.shopflow.dto.auth.RegisterRequest;
import com.shopflow.dto.catalog.CategoryRequest;
import com.shopflow.entity.Role;
import com.shopflow.entity.RoleName;
import com.shopflow.entity.User;
import com.shopflow.repository.RoleRepository;
import com.shopflow.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Set;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthAndRbacIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private String adminToken;
    private String customerToken;

    @BeforeEach
    void setUp() throws Exception {
        Role adminRole = roleRepository.findByName(RoleName.ROLE_ADMIN)
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleName.ROLE_ADMIN).build()));
        Role customerRole = roleRepository.findByName(RoleName.ROLE_CUSTOMER)
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleName.ROLE_CUSTOMER).build()));

        if (!userRepository.existsByEmailIgnoreCase("admin-rbac@shopflow.com")) {
            userRepository.save(User.builder()
                    .email("admin-rbac@shopflow.com")
                    .passwordHash(passwordEncoder.encode("AdminPass123!"))
                    .fullName("Admin User")
                    .enabled(true)
                    .roles(Set.of(adminRole, customerRole))
                    .build());
        }

        LoginRequest adminLogin = new LoginRequest();
        adminLogin.setEmail("admin-rbac@shopflow.com");
        adminLogin.setPassword("AdminPass123!");
        String adminRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(adminLogin)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        adminToken = objectMapper.readTree(adminRes).path("data").path("accessToken").asText();

        String custEmail = "customer-" + System.nanoTime() + "@shopflow.com";
        RegisterRequest reg = new RegisterRequest();
        reg.setEmail(custEmail);
        reg.setPassword("CustomerPass123!");
        reg.setFullName("Customer User");
        String custRes = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reg)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        customerToken = objectMapper.readTree(custRes).path("data").path("accessToken").asText();
    }

    @Test
    void protectedEndpoint_withoutToken_shouldReturn401() throws Exception {
        mockMvc.perform(get("/api/v1/cart"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminEndpoint_asCustomer_shouldReturn403() throws Exception {
        CategoryRequest req = new CategoryRequest();
        req.setName("Electronics-" + System.nanoTime());

        mockMvc.perform(post("/api/v1/categories")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminEndpoint_asAdmin_shouldReturn201() throws Exception {
        CategoryRequest req = new CategoryRequest();
        req.setName("Gadgets-" + System.nanoTime());
        req.setDescription("Tech gadgets");

        mockMvc.perform(post("/api/v1/categories")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true));
    }
}
