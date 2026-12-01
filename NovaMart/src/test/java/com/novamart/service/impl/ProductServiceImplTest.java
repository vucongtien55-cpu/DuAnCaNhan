package com.novamart.service.impl;

import com.novamart.entity.Product;
import com.novamart.entity.Shop;
import com.novamart.entity.User;
import com.novamart.exception.BadRequestException;
import com.novamart.exception.ResourceNotFoundException;
import com.novamart.repository.ProductRepository;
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
class ProductServiceImplTest {

    @Mock private ProductRepository productRepository;
    @Mock private UserRepository userRepository;
    @InjectMocks private ProductServiceImpl service;

    private final User owner = User.builder().id(1L).email("o@x.com").build();
    private final Product product = Product.builder().id(5L).status("ACTIVE")
            .shop(Shop.builder().id(2L).owner(owner).status("ACTIVE").build()).build();

    @Test
    void deleteMarksTheProductAndItCannotBeDeletedAgain() {
        when(userRepository.findByEmail("o@x.com")).thenReturn(Optional.of(owner));
        when(productRepository.findById(5L)).thenReturn(Optional.of(product));

        service.deleteProduct("o@x.com", 5L);

        assertEquals("DELETED", product.getStatus());
        assertThrows(ResourceNotFoundException.class, () -> service.deleteProduct("o@x.com", 5L));
    }

    @Test
    void anotherSellerCannotDelete() {
        User stranger = User.builder().id(9L).build();
        when(userRepository.findByEmail("s@x.com")).thenReturn(Optional.of(stranger));
        when(productRepository.findById(5L)).thenReturn(Optional.of(product));

        assertThrows(BadRequestException.class, () -> service.deleteProduct("s@x.com", 5L));
        assertEquals("ACTIVE", product.getStatus());
    }
}
