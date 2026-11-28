package com.novamart.service.impl;

import com.novamart.entity.*;
import com.novamart.exception.BadRequestException;
import com.novamart.repository.*;
import com.novamart.service.InventoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderServiceImplTest {

    @Mock private OrderRepository orderRepository;
    @Mock private ShopOrderRepository shopOrderRepository;
    @Mock private OrderItemRepository orderItemRepository;
    @Mock private UserRepository userRepository;
    @Mock private InventoryService inventoryService;
    @Mock private com.novamart.service.PaymentService paymentService;
    @InjectMocks private OrderServiceImpl service;

    private ShopOrder shopOrder;

    @BeforeEach
    void setUp() {
        User seller = User.builder().id(1L).email("s@example.com").roles(Set.of()).build();
        Order order = Order.builder().id(10L).status("PENDING").customer(User.builder().id(2L).build()).build();
        shopOrder = ShopOrder.builder().id(20L).order(order).status("PENDING")
                .shop(Shop.builder().id(5L).name("Shop").owner(seller).build()).build();
        OrderItem item = OrderItem.builder().variant(ProductVariant.builder().id(7L).build()).quantity(3).build();

        when(userRepository.findByEmail("s@example.com")).thenReturn(Optional.of(seller));
        when(shopOrderRepository.findOrderIdById(20L)).thenReturn(Optional.of(10L));
        when(orderRepository.findByIdWithLock(10L)).thenReturn(Optional.of(order));
        when(shopOrderRepository.findById(20L)).thenReturn(Optional.of(shopOrder));
        lenient().when(shopOrderRepository.save(shopOrder)).thenReturn(shopOrder);
        lenient().when(shopOrderRepository.findByOrderId(10L)).thenReturn(List.of(shopOrder));
        lenient().when(orderItemRepository.findByShopOrderId(20L)).thenReturn(List.of(item));
    }

    private void setStatus(String status) {
        service.updateShopOrderStatus("s@example.com", 20L, status);
    }

    @Test
    void cancellingThroughStatusUpdateReturnsStock() {
        setStatus("CANCELLED");

        verify(inventoryService).releaseStock(7L, 3, 10L);
        verify(inventoryService, never()).commitStock(anyLong(), anyInt(), anyLong());
    }

    @Test
    void sellerCannotSkipOrGoBackSteps() {
        assertThrows(BadRequestException.class, () -> setStatus("DELIVERED"));
        setStatus("CONFIRMED");
        assertThrows(BadRequestException.class, () -> setStatus("PENDING"));
        assertThrows(BadRequestException.class, () -> setStatus("SHIPPING"));
        assertEquals("CONFIRMED", shopOrder.getStatus());
    }

    @Test
    void deliveringConsumesReservedStock() {
        shopOrder.setStatus("SHIPPING");
        setStatus("DELIVERED");

        verify(inventoryService).commitStock(7L, 3, 10L);
        verify(inventoryService, never()).releaseStock(anyLong(), anyInt(), anyLong());
    }

    @Test
    void finishedOrderCannotChangeSoStockIsHandledOnce() {
        shopOrder.setStatus("SHIPPING");
        setStatus("DELIVERED");

        assertThrows(BadRequestException.class, () -> setStatus("PENDING"));
        assertThrows(BadRequestException.class, () -> setStatus("CANCELLED"));
        verify(inventoryService, times(1)).commitStock(anyLong(), anyInt(), anyLong());
        verify(inventoryService, never()).releaseStock(anyLong(), anyInt(), anyLong());
    }

    @Test
    void unknownStatusIsRejected() {
        assertThrows(BadRequestException.class, () -> setStatus("ABCXYZ"));
        assertEquals("PENDING", shopOrder.getStatus());
    }
}
