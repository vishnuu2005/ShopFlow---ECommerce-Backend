package com.shopflow.payment;

import com.shopflow.dto.payment.PaymentRequest;
import com.shopflow.dto.payment.PaymentResponse;
import com.shopflow.entity.*;
import com.shopflow.exception.ConflictException;
import com.shopflow.inventory.InventoryService;
import com.shopflow.mapper.OrderMapper;
import com.shopflow.repository.OrderRepository;
import com.shopflow.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private OrderRepository orderRepository;
    @Mock
    private PaymentGateway paymentGateway;
    @Mock
    private InventoryService inventoryService;
    @Spy
    private OrderMapper orderMapper = new OrderMapper();

    @InjectMocks
    private PaymentService paymentService;

    private User user;
    private Order pendingOrder;

    @BeforeEach
    void setUp() {
        user = User.builder().id(100L).email("buyer@shopflow.com").build();
        Product product = Product.builder().id(1L).name("Keyboard").sku("KB-1").build();
        OrderItem item = OrderItem.builder()
                .product(product)
                .productName("Keyboard")
                .productSku("KB-1")
                .unitPrice(new BigDecimal("99.99"))
                .quantity(2)
                .lineTotal(new BigDecimal("199.98"))
                .build();

        pendingOrder = Order.builder()
                .id(50L)
                .orderNumber("ORD-TEST123")
                .user(user)
                .status(OrderStatus.PENDING)
                .totalAmount(new BigDecimal("199.98"))
                .reservationExpiresAt(Instant.now().plus(15, ChronoUnit.MINUTES))
                .items(List.of(item))
                .build();
    }

    @Test
    void processPayment_success_shouldConfirmOrderAndCommitStock() {
        PaymentRequest req = new PaymentRequest();
        req.setOrderId(50L);
        req.setIdempotencyKey("idem-1");
        req.setSimulatedOutcome("SUCCEED");

        when(paymentRepository.findByIdempotencyKey("idem-1")).thenReturn(Optional.empty());
        when(orderRepository.findById(50L)).thenReturn(Optional.of(pendingOrder));
        when(paymentGateway.charge("ORD-TEST123", new BigDecimal("199.98"), "idem-1", "SUCCEED"))
                .thenReturn(new PaymentGatewayResult(PaymentStatus.SUCCEEDED, "TXN-OK", "MOCK_GATEWAY", null));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            p.setId(1L);
            return p;
        });

        PaymentResponse res = paymentService.processPayment(100L, req);

        assertThat(res.getStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(pendingOrder.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        verify(inventoryService).commitReservedStock(1L, 2);
        verify(orderRepository).save(pendingOrder);
    }

    @Test
    void processPayment_failure_shouldCancelOrderAndReleaseStock() {
        PaymentRequest req = new PaymentRequest();
        req.setOrderId(50L);
        req.setIdempotencyKey("idem-fail");
        req.setSimulatedOutcome("FAIL");

        when(paymentRepository.findByIdempotencyKey("idem-fail")).thenReturn(Optional.empty());
        when(orderRepository.findById(50L)).thenReturn(Optional.of(pendingOrder));
        when(paymentGateway.charge("ORD-TEST123", new BigDecimal("199.98"), "idem-fail", "FAIL"))
                .thenReturn(new PaymentGatewayResult(PaymentStatus.FAILED, "TXN-FAIL", "MOCK_GATEWAY", "Declined"));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentResponse res = paymentService.processPayment(100L, req);

        assertThat(res.getStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(pendingOrder.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        verify(inventoryService).releaseReservedStock(1L, 2);
    }

    @Test
    void processPayment_duplicateIdempotencyKey_shouldReturnExistingPaymentWithoutRecharging() {
        PaymentRequest req = new PaymentRequest();
        req.setOrderId(50L);
        req.setIdempotencyKey("idem-dup");

        Payment existing = Payment.builder()
                .id(77L)
                .order(pendingOrder)
                .transactionReference("TXN-EXISTING")
                .idempotencyKey("idem-dup")
                .amount(new BigDecimal("199.98"))
                .status(PaymentStatus.SUCCEEDED)
                .provider("MOCK_GATEWAY")
                .build();

        when(paymentRepository.findByIdempotencyKey("idem-dup")).thenReturn(Optional.of(existing));

        PaymentResponse res = paymentService.processPayment(100L, req);

        assertThat(res.getTransactionReference()).isEqualTo("TXN-EXISTING");
        verifyNoInteractions(paymentGateway, inventoryService);
    }

    @Test
    void processPayment_idempotencyKeyUsedForDifferentOrder_shouldThrowConflict() {
        PaymentRequest req = new PaymentRequest();
        req.setOrderId(999L);
        req.setIdempotencyKey("idem-dup");

        Payment existing = Payment.builder()
                .id(77L)
                .order(pendingOrder)
                .idempotencyKey("idem-dup")
                .build();

        when(paymentRepository.findByIdempotencyKey("idem-dup")).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> paymentService.processPayment(100L, req))
                .isInstanceOf(ConflictException.class);
    }
}
