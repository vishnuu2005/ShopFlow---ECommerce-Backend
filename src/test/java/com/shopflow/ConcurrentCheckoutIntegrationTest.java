package com.shopflow;

import com.shopflow.dto.cart.AddToCartRequest;
import com.shopflow.dto.order.CheckoutRequest;
import com.shopflow.entity.*;
import com.shopflow.exception.InsufficientStockException;
import com.shopflow.repository.*;
import com.shopflow.service.CartService;
import com.shopflow.service.OrderService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class ConcurrentCheckoutIntegrationTest {

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private CategoryRepository categoryRepository;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private InventoryRepository inventoryRepository;
    @Autowired
    private CartService cartService;
    @Autowired
    private OrderService orderService;

    @Test
    void concurrentCheckouts_shouldNeverOversellLimitedStock() throws Exception {
        Role customerRole = roleRepository.findByName(RoleName.ROLE_CUSTOMER)
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleName.ROLE_CUSTOMER).build()));

        Category category = categoryRepository.save(Category.builder()
                .name("Limited-" + System.nanoTime())
                .slug("limited-" + System.nanoTime())
                .build());

        Product product = Product.builder()
                .sku("CONC-" + System.nanoTime())
                .name("Limited Edition GPU")
                .price(new BigDecimal("999.00"))
                .category(category)
                .active(true)
                .build();
        Inventory inventory = Inventory.builder()
                .product(product)
                .availableQuantity(2)
                .reservedQuantity(0)
                .build();
        product.setInventory(inventory);
        Product savedProduct = productRepository.save(product);

        int numBuyers = 5;
        List<Long> buyerIds = new ArrayList<>();
        for (int i = 0; i < numBuyers; i++) {
            User buyer = userRepository.save(User.builder()
                    .email("conc-buyer-" + i + "-" + System.nanoTime() + "@shopflow.com")
                    .passwordHash("hash")
                    .fullName("Buyer " + i)
                    .enabled(true)
                    .roles(Set.of(customerRole))
                    .build());

            AddToCartRequest addReq = new AddToCartRequest();
            addReq.setProductId(savedProduct.getId());
            addReq.setQuantity(1);
            cartService.addItem(buyer.getId(), addReq);
            buyerIds.add(buyer.getId());
        }

        ExecutorService executor = Executors.newFixedThreadPool(numBuyers);
        CountDownLatch readyLatch = new CountDownLatch(numBuyers);
        CountDownLatch startLatch = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger(0);
        AtomicInteger stockFailures = new AtomicInteger(0);

        List<Future<?>> futures = new ArrayList<>();
        for (Long buyerId : buyerIds) {
            futures.add(executor.submit(() -> {
                readyLatch.countDown();
                try {
                    startLatch.await();
                    CheckoutRequest req = new CheckoutRequest();
                    req.setShippingAddress("123 Concurrent Way, Tech City");
                    orderService.checkout(buyerId, req);
                    successes.incrementAndGet();
                } catch (InsufficientStockException ex) {
                    stockFailures.incrementAndGet();
                } catch (Exception ex) {
                    throw new RuntimeException(ex);
                }
            }));
        }

        readyLatch.await(5, TimeUnit.SECONDS);
        startLatch.countDown();
        for (Future<?> future : futures) {
            future.get(10, TimeUnit.SECONDS);
        }
        executor.shutdown();

        assertThat(successes.get()).isEqualTo(2);
        assertThat(stockFailures.get()).isEqualTo(3);

        Inventory finalInventory = inventoryRepository.findByProductId(savedProduct.getId()).orElseThrow();
        assertThat(finalInventory.getAvailableQuantity()).isEqualTo(0);
        assertThat(finalInventory.getReservedQuantity()).isEqualTo(2);
    }
}
