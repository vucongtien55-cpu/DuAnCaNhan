package com.novamart.service.impl;

import com.novamart.entity.*;
import com.novamart.exception.BadRequestException;
import com.novamart.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminActionsTest {

    @Mock private UserRepository userRepository;
    @Mock private OrderRepository orderRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private ShopRepository shopRepository;

    @InjectMocks private UserServiceImpl users;
    @InjectMocks private PaymentServiceImpl payments;
    @InjectMocks private CategoryServiceImpl categories;

    @Test
    void lockingRevokesTokensAndAdminsCannotBeLocked() {
        User customer = User.builder().id(2L).email("c@x.com").status("ACTIVE").tokenVersion(1).roles(Set.of()).build();
        User admin = User.builder().id(3L).email("a2@x.com")
                .roles(Set.of(Role.builder().name(RoleName.ROLE_ADMIN).build())).build();
        when(userRepository.findById(2L)).thenReturn(Optional.of(customer));
        when(userRepository.findById(3L)).thenReturn(Optional.of(admin));
        when(userRepository.save(customer)).thenReturn(customer);

        users.setLocked("admin@x.com", 2L, true);

        assertEquals("LOCKED", customer.getStatus());
        assertEquals(2, customer.getTokenVersion());
        assertThrows(BadRequestException.class, () -> users.setLocked("admin@x.com", 3L, true));
    }

    @Test
    void lockingASellerSuspendsTheShopAndUnlockingRestoresOnlyThatSuspension() {
        User owner = User.builder().id(2L).email("s@x.com").status("ACTIVE").roles(Set.of()).build();
        Shop shop = Shop.builder().id(4L).owner(owner).status("ACTIVE").build();
        when(userRepository.findById(2L)).thenReturn(Optional.of(owner));
        when(userRepository.save(owner)).thenReturn(owner);
        when(shopRepository.findByOwnerId(2L)).thenReturn(Optional.of(shop));

        users.setLocked("admin@x.com", 2L, true);
        assertEquals("SUSPENDED", shop.getStatus());
        users.setLocked("admin@x.com", 2L, false);
        assertEquals("ACTIVE", shop.getStatus());

        // Shop Admin đã khóa vì lý do khác thì mở tài khoản không mở lại shop
        shop.setStatus("SUSPENDED");
        shop.setAdminNote("vi pham");
        users.setLocked("admin@x.com", 2L, true);
        users.setLocked("admin@x.com", 2L, false);
        assertEquals("SUSPENDED", shop.getStatus());
    }

    @Test
    void refundIsRecordedOnlyOnce() {
        Order order = Order.builder().id(1L).build();
        Payment payment = Payment.builder().order(order).method("MOCK_ONLINE").status("PARTIAL_REFUND")
                .amount(BigDecimal.valueOf(300)).refundAmount(BigDecimal.valueOf(100)).build();
        when(orderRepository.findByIdWithLock(1L)).thenReturn(Optional.of(order));
        when(paymentRepository.findByOrderId(1L)).thenReturn(Optional.of(payment));
        when(paymentRepository.save(payment)).thenReturn(payment);

        payments.markRefunded(1L);

        assertEquals("REFUNDED", payment.getStatus());
        assertEquals(BigDecimal.valueOf(200), payment.getAmount());
        assertThrows(BadRequestException.class, () -> payments.markRefunded(1L));
    }

    @Test
    void categoryCannotBecomeItsOwnDescendant() {
        Category root = Category.builder().id(1L).name("Goc").build();
        Category child = Category.builder().id(2L).name("Con").parent(root).build();
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(root));
        when(categoryRepository.findById(2L)).thenReturn(Optional.of(child));

        assertThrows(BadRequestException.class, () -> categories.updateCategory(1L, "Goc", null, 2L, true));
        assertNull(root.getParent());
    }
}
