package com.shopflow.payment;

import com.shopflow.dto.payment.PaymentRequest;
import com.shopflow.dto.payment.PaymentResponse;
import com.shopflow.entity.*;
import com.shopflow.exception.BadRequestException;
import com.shopflow.exception.ConflictException;
import com.shopflow.exception.ResourceNotFoundException;
import com.shopflow.exception.UnauthorizedException;
import com.shopflow.inventory.InventoryService;
import com.shopflow.mapper.OrderMapper;
import com.shopflow.repository.OrderRepository;
import com.shopflow.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final OrderRepository orderRepository;
    private final PaymentGateway paymentGateway;
    private final InventoryService inventoryService;
    private final OrderMapper orderMapper;

    @Transactional
    public PaymentResponse processPayment(Long userId, PaymentRequest request) {
        Optional<Payment> existingPayment = paymentRepository.findByIdempotencyKey(request.getIdempotencyKey());
        if (existingPayment.isPresent()) {
            Payment payment = existingPayment.get();
            if (!payment.getOrder().getId().equals(request.getOrderId())) {
                throw new ConflictException("Idempotency key already used for a different order");
            }
            if (!payment.getOrder().getUser().getId().equals(userId)) {
                throw new UnauthorizedException("You do not have access to this payment");
            }
            return orderMapper.toPaymentResponse(payment);
        }

        Order order = orderRepository.findById(request.getOrderId())
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with ID: " + request.getOrderId()));

        if (!order.getUser().getId().equals(userId)) {
            throw new UnauthorizedException("You do not have access to this order");
        }

        if (order.getStatus() != OrderStatus.PENDING) {
            throw new BadRequestException("Order is not in PENDING state. Current status: " + order.getStatus());
        }

        if (order.getReservationExpiresAt() != null && order.getReservationExpiresAt().isBefore(Instant.now())) {
            releaseOrderStock(order);
            order.setStatus(OrderStatus.CANCELLED);
            orderRepository.save(order);
            throw new ConflictException("Checkout reservation has expired and order was cancelled");
        }

        PaymentGatewayResult gatewayResult = paymentGateway.charge(
                order.getOrderNumber(),
                order.getTotalAmount(),
                request.getIdempotencyKey(),
                request.getSimulatedOutcome()
        );

        Payment payment = Payment.builder()
                .order(order)
                .transactionReference(gatewayResult.transactionReference())
                .idempotencyKey(request.getIdempotencyKey())
                .amount(order.getTotalAmount())
                .status(gatewayResult.status())
                .provider(gatewayResult.provider())
                .failureReason(gatewayResult.failureReason())
                .build();

        Payment savedPayment = paymentRepository.save(payment);

        if (gatewayResult.status() == PaymentStatus.SUCCEEDED) {
            order.setStatus(OrderStatus.CONFIRMED);
            order.setReservationExpiresAt(null);
            for (OrderItem item : order.getItems()) {
                inventoryService.commitReservedStock(item.getProduct().getId(), item.getQuantity());
            }
            orderRepository.save(order);
        } else if (gatewayResult.status() == PaymentStatus.FAILED) {
            releaseOrderStock(order);
            order.setStatus(OrderStatus.CANCELLED);
            order.setReservationExpiresAt(null);
            orderRepository.save(order);
        }

        return orderMapper.toPaymentResponse(savedPayment);
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> getOrderPayments(Long userId, Long orderId, boolean isAdmin) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with ID: " + orderId));
        if (!isAdmin && !order.getUser().getId().equals(userId)) {
            throw new UnauthorizedException("You do not have access to this order");
        }
        return paymentRepository.findByOrderIdOrderByCreatedAtDesc(orderId).stream()
                .map(orderMapper::toPaymentResponse)
                .toList();
    }

    private void releaseOrderStock(Order order) {
        for (OrderItem item : order.getItems()) {
            inventoryService.releaseReservedStock(item.getProduct().getId(), item.getQuantity());
        }
    }
}
