package com.lyrashop.address.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.lyrashop.address.dto.AddressRequest;
import com.lyrashop.address.entity.ShippingAddress;
import com.lyrashop.address.repository.ShippingAddressRepository;
import com.lyrashop.user.repository.UserRepository;
import com.lyrashop.user.entity.User;

@ExtendWith(MockitoExtension.class)
class AddressServiceTests {
    @Mock ShippingAddressRepository addresses;
    @Mock UserRepository users;
    private AddressService service;

    @BeforeEach void setUp() { service = new AddressService(addresses, users); }

    @Test void makesTheFirstAddressDefault() {
        UUID userId = UUID.randomUUID();
        AddressRequest request = new AddressRequest("Nguyen Van A", "0912345678", "1 Le Loi", null,
                "Quan 1", "TP HCM", false);
        when(users.findByIdForUpdate(userId)).thenReturn(Optional.of(mock(User.class)));
        when(addresses.findAllByUserIdOrderByDefaultAddressDescCreatedAtAsc(userId)).thenReturn(List.of());
        when(addresses.saveAndFlush(any(ShippingAddress.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var result = service.create(userId, request);

        assertThat(result.isDefault()).isTrue();
        verify(users).findByIdForUpdate(userId);
    }

    @Test void neverReturnsAnAddressOwnedByAnotherUser() {
        UUID userId = UUID.randomUUID();
        UUID addressId = UUID.randomUUID();
        when(users.findByIdForUpdate(userId)).thenReturn(Optional.of(mock(User.class)));
        when(addresses.findByIdAndUserId(addressId, userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.setDefault(userId, addressId))
                .isInstanceOf(AddressNotFoundException.class);
    }
}
