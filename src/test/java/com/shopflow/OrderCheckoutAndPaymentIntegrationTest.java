package com.shopflow;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopflow.dto.auth.LoginRequest;
import com.shopflow.dto.auth.RegisterRequest;
import com.shopflow.dto.cart.AddToCartRequest;
import com.shopflow.dto.catalog.CategoryRequest;
import com.shopflow.dto.catalog.ProductRequest;
import com.shopflow.dto.order.CheckoutRequest;
import com.shopflow.dto.payment.PaymentRequest;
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

import java.math.BigDecimal;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OrderCheckoutAndPaymentIntegrationTest {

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
    private Long productId;

    @BeforeEach
    void setUp() throws Exception {
        Role adminRole = roleRepository.findByName(RoleName.ROLE_ADMIN)
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleName.ROLE_ADMIN).build()));
        Role customerRole = roleRepository.findByName(RoleName.ROLE_CUSTOMER)
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleName.ROLE_CUSTOMER).build()));

        if (!userRepository.existsByEmailIgnoreCase("admin-flow@shopflow.com")) {
            userRepository.save(User.builder()
                    .email("admin-flow@shopflow.com")
                    .passwordHash(passwordEncoder.encode("AdminPass123!"))
                    .fullName("Flow Admin")
                    .enabled(true)
                    .roles(Set.of(adminRole, customerRole))
                    .build());
        }

        LoginRequest adminLogin = new LoginRequest();
        adminLogin.setEmail("admin-flow@shopflow.com");
        adminLogin.setPassword("AdminPass123!");
        adminToken = extractToken(mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(adminLogin)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        RegisterRequest reg = new RegisterRequest();
        reg.setEmail("buyer-" + System.nanoTime() + "@shopflow.com");
        reg.setPassword("BuyerPass123!");
        reg.setFullName("Buyer Flow");
        customerToken = extractToken(mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reg)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());

        CategoryRequest catReq = new CategoryRequest();
        catReq.setName("Audio-" + System.nanoTime());
        String catJson = mockMvc.perform(post("/api/v1/categories")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(catReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Long categoryId = objectMapper.readTree(catJson).path("data").path("id").asLong();

        ProductRequest prodReq = new ProductRequest();
        prodReq.setSku("SKU-" + System.nanoTime());
        prodReq.setName("Noise Cancelling Headphones");
        prodReq.setPrice(new BigDecimal("150.00"));
        prodReq.setCategoryId(categoryId);
        prodReq.setInitialStock(10);

        String prodJson = mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(prodReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        productId = objectMapper.readTree(prodJson).path("data").path("id").asLong();
    }

    @Test
    void fullCheckoutAndIdempotentPaymentFlow_shouldSucceedAndCommitInventory() throws Exception {
        AddToCartRequest addReq = new AddToCartRequest();
        addReq.setProductId(productId);
        addReq.setQuantity(3);

        mockMvc.perform(post("/api/v1/cart/items")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(addReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalAmount").value(450.00));

        CheckoutRequest checkoutReq = new CheckoutRequest();
        checkoutReq.setShippingAddress("742 Evergreen Terrace, Springfield");

        String orderJson = mockMvc.perform(post("/api/v1/checkout")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(checkoutReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        Long orderId = objectMapper.readTree(orderJson).path("data").path("id").asLong();

        // Verify inventory is reserved (7 available, 3 reserved)
        mockMvc.perform(get("/api/v1/inventory/" + productId)
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.availableQuantity").value(7))
                .andExpect(jsonPath("$.data.reservedQuantity").value(3));

        // Process payment with idempotency key
        PaymentRequest payReq = new PaymentRequest();
        payReq.setOrderId(orderId);
        payReq.setIdempotencyKey("idem-" + orderId);
        payReq.setSimulatedOutcome("SUCCEED");

        String pay1 = mockMvc.perform(post("/api/v1/payments")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUCCEEDED"))
                .andReturn().getResponse().getContentAsString();

        // Retry with same idempotency key -> same transaction reference
        String pay2 = mockMvc.perform(post("/api/v1/payments")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payReq)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        String tx1 = objectMapper.readTree(pay1).path("data").path("transactionReference").asText();
        String tx2 = objectMapper.readTree(pay2).path("data").path("transactionReference").asText();
        assertThat(tx1).isEqualTo(tx2);

        // Verify order is CONFIRMED and reserved stock is committed (0 reserved, 7 available)
        mockMvc.perform(get("/api/v1/orders/" + orderId)
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));

        mockMvc.perform(get("/api/v1/inventory/" + productId)
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.availableQuantity").value(7))
                .andExpect(jsonPath("$.data.reservedQuantity").value(0));
    }

    @Test
    void failedPayment_shouldCancelOrderAndReleaseReservedStock() throws Exception {
        AddToCartRequest addReq = new AddToCartRequest();
        addReq.setProductId(productId);
        addReq.setQuantity(4);

        mockMvc.perform(post("/api/v1/cart/items")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(addReq)))
                .andExpect(status().isOk());

        CheckoutRequest checkoutReq = new CheckoutRequest();
        checkoutReq.setShippingAddress("221B Baker Street, London");

        String orderJson = mockMvc.perform(post("/api/v1/checkout")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(checkoutReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Long orderId = objectMapper.readTree(orderJson).path("data").path("id").asLong();

        PaymentRequest payReq = new PaymentRequest();
        payReq.setOrderId(orderId);
        payReq.setIdempotencyKey("idem-fail-" + orderId);
        payReq.setSimulatedOutcome("FAIL");

        mockMvc.perform(post("/api/v1/payments")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("FAILED"));

        // Stock should be fully restored to 10 available, 0 reserved
        mockMvc.perform(get("/api/v1/inventory/" + productId)
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.availableQuantity").value(10))
                .andExpect(jsonPath("$.data.reservedQuantity").value(0));
    }

    private String extractToken(String responseBody) throws Exception {
        JsonNode root = objectMapper.readTree(responseBody);
        return root.path("data").path("accessToken").asText();
    }
}
