package com.lyrashop.address.service;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.lyrashop.address.dto.AddressRequest;
import com.lyrashop.address.dto.AddressResponse;
import com.lyrashop.address.entity.ShippingAddress;
import com.lyrashop.address.repository.ShippingAddressRepository;
import com.lyrashop.user.repository.UserRepository;
import com.lyrashop.user.service.UserNotFoundException;

@Service
public class AddressService {
    private final ShippingAddressRepository addresses;
    private final UserRepository users;
    public AddressService(ShippingAddressRepository addresses, UserRepository users) {
        this.addresses = addresses;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public List<AddressResponse> list(UUID userId) {
        return addresses.findAllByUserIdOrderByDefaultAddressDescCreatedAtAsc(userId).stream()
                .map(AddressResponse::from).toList();
    }

    @Transactional
    public AddressResponse create(UUID userId, AddressRequest request) {
        lockUser(userId);
        var existing = addresses.findAllByUserIdOrderByDefaultAddressDescCreatedAtAsc(userId);
        boolean makeDefault = request.isDefault() || existing.stream().noneMatch(ShippingAddress::isDefaultAddress);
        if (makeDefault) existing.forEach(ShippingAddress::removeDefault);
        var address = ShippingAddress.create(userId, request.recipientName(), request.phone(), request.addressLine(),
                request.ward(), request.district(), request.city(), makeDefault);
        return AddressResponse.from(addresses.saveAndFlush(address));
    }

    @Transactional
    public AddressResponse update(UUID userId, UUID id, AddressRequest request) {
        lockUser(userId);
        ShippingAddress address = require(userId, id);
        var existing = addresses.findAllByUserIdOrderByDefaultAddressDescCreatedAtAsc(userId);
        boolean makeDefault = request.isDefault() || address.isDefaultAddress()
                || existing.stream().noneMatch(ShippingAddress::isDefaultAddress);
        if (makeDefault) existing.stream().filter(other -> !other.getId().equals(id)).forEach(ShippingAddress::removeDefault);
        address.update(request.recipientName(), request.phone(), request.addressLine(), request.ward(),
                request.district(), request.city(), makeDefault);
        return AddressResponse.from(addresses.saveAndFlush(address));
    }

    @Transactional
    public void delete(UUID userId, UUID id) {
        lockUser(userId);
        ShippingAddress address = require(userId, id);
        boolean wasDefault = address.isDefaultAddress();
        addresses.delete(address);
        addresses.flush();
        if (wasDefault) {
            addresses.findAllByUserIdOrderByDefaultAddressDescCreatedAtAsc(userId).stream().findFirst()
                    .ifPresent(next -> { next.makeDefault(); addresses.save(next); });
        }
    }

    @Transactional
    public AddressResponse setDefault(UUID userId, UUID id) {
        lockUser(userId);
        ShippingAddress address = require(userId, id);
        addresses.findAllByUserIdOrderByDefaultAddressDescCreatedAtAsc(userId).stream()
                .filter(other -> !other.getId().equals(id)).forEach(ShippingAddress::removeDefault);
        address.makeDefault();
        return AddressResponse.from(addresses.saveAndFlush(address));
    }

    private ShippingAddress require(UUID userId, UUID id) {
        return addresses.findByIdAndUserId(id, userId).orElseThrow(AddressNotFoundException::new);
    }

    private void lockUser(UUID userId) {
        users.findByIdForUpdate(userId).orElseThrow(UserNotFoundException::new);
    }
}
