package com.novamart.service.impl;

import com.novamart.dto.request.ApplyShopRequest;
import com.novamart.entity.Shop;
import com.novamart.entity.User;
import com.novamart.exception.BadRequestException;
import com.novamart.exception.ResourceNotFoundException;
import com.novamart.repository.ShopRepository;
import com.novamart.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ShopServiceImplTest {

    @Mock private ShopRepository shopRepository;
    @Mock private UserRepository userRepository;
    @InjectMocks private ShopServiceImpl service;

    private final User owner = User.builder().id(1L).email("o@x.com").build();

    private Shop shop(String status) {
        return Shop.builder().id(9L).owner(owner).name("Shop").slug("shop").status(status).adminNote("ghi chu").build();
    }

    @Test
    void rejectedSellerCanApplyAgainOnTheSameRecord() {
        Shop rejected = shop("REJECTED");
        when(userRepository.findByEmail("o@x.com")).thenReturn(Optional.of(owner));
        when(shopRepository.findByOwnerId(1L)).thenReturn(Optional.of(rejected));
        when(shopRepository.save(rejected)).thenReturn(rejected);
        ApplyShopRequest request = new ApplyShopRequest();
        request.setName("Shop");
        request.setContactPhone("0912345678");

        service.applyShop("o@x.com", request);

        assertEquals("PENDING", rejected.getStatus());
        assertNull(rejected.getAdminNote());
    }

    @Test
    void onlyPendingCanBeRejectedAndOnlyActiveSuspended() {
        when(shopRepository.findById(9L)).thenReturn(Optional.of(shop("ACTIVE")), Optional.of(shop("PENDING")));

        assertThrows(BadRequestException.class, () -> service.rejectShop(9L, "x"));
        assertThrows(BadRequestException.class, () -> service.suspendShop(9L, "x"));
    }

    @Test
    void publicPageHidesInactiveShopsAndInternalNotes() {
        when(shopRepository.findBySlug("shop")).thenReturn(Optional.of(shop("PENDING")), Optional.of(shop("ACTIVE")));

        assertThrows(ResourceNotFoundException.class, () -> service.getShopBySlug("shop"));
        assertNull(service.getShopBySlug("shop").getAdminNote());
        assertNull(service.getShopBySlug("shop").getOwnerId());
    }
}
