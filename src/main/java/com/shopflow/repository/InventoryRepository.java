package com.shopflow.repository;

import com.shopflow.entity.Inventory;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface InventoryRepository extends JpaRepository<Inventory, Long> {

    Optional<Inventory> findByProductId(Long productId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints({@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000")})
    @Query("SELECT i FROM Inventory i WHERE i.product.id = :productId")
    Optional<Inventory> findByProductIdForUpdate(@Param("productId") Long productId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Inventory i SET i.availableQuantity = i.availableQuantity - :qty, " +
           "i.reservedQuantity = i.reservedQuantity + :qty, i.version = i.version + 1 " +
           "WHERE i.product.id = :productId AND i.availableQuantity >= :qty")
    int reserveStockAtomic(@Param("productId") Long productId, @Param("qty") int qty);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Inventory i SET i.reservedQuantity = CASE WHEN i.reservedQuantity >= :qty THEN i.reservedQuantity - :qty ELSE 0 END, " +
           "i.version = i.version + 1 WHERE i.product.id = :productId")
    int commitReservedStockAtomic(@Param("productId") Long productId, @Param("qty") int qty);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Inventory i SET i.availableQuantity = i.availableQuantity + :qty, " +
           "i.reservedQuantity = CASE WHEN i.reservedQuantity >= :qty THEN i.reservedQuantity - :qty ELSE 0 END, " +
           "i.version = i.version + 1 WHERE i.product.id = :productId")
    int releaseReservedStockAtomic(@Param("productId") Long productId, @Param("qty") int qty);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Inventory i SET i.availableQuantity = i.availableQuantity + :qty, " +
           "i.version = i.version + 1 WHERE i.product.id = :productId")
    int restoreAvailableStockAtomic(@Param("productId") Long productId, @Param("qty") int qty);
}
