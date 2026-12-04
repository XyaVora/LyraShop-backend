package com.lyrashop.cart.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

import com.lyrashop.cart.entity.CartItem;

public interface CartItemRepository extends JpaRepository<CartItem, Long> {

    List<CartItem> findAllByCartIdOrderByIdAsc(UUID cartId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<CartItem> findByCartIdAndVariantId(UUID cartId, UUID variantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<CartItem> findByIdAndCartId(Long id, UUID cartId);

    void deleteAllByCartId(UUID cartId);
}
