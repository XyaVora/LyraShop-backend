package com.lyrashop.address.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.lyrashop.address.entity.ShippingAddress;

public interface ShippingAddressRepository extends JpaRepository<ShippingAddress, UUID> {
    List<ShippingAddress> findAllByUserIdOrderByDefaultAddressDescCreatedAtAsc(UUID userId);
    Optional<ShippingAddress> findByIdAndUserId(UUID id, UUID userId);
    long countByUserId(UUID userId);

}
