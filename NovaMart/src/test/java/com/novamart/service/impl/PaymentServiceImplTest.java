package com.novamart.service.impl;

import com.novamart.entity.Order;
import com.novamart.entity.Payment;
import com.novamart.entity.ShopOrder;
import com.novamart.exception.BadRequestException;
import com.novamart.repository.OrderRepository;
import com.novamart.repository.PaymentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceImplTest {

    @Mock private PaymentRepository paymentRepository;
    @Mock private OrderRepository orderRepository;
    @InjectMocks private PaymentServiceImpl service;

    private final Order order = Order.builder().id(1L).status("PROCESSING").grandTotal(money(300)).build();

    private static BigDecimal money(long value) {
        return BigDecimal.valueOf(value);
    }

    private static ShopOrder part(String status, long subtotal) {
        return ShopOrder.builder().status(status).subtotal(money(subtotal)).build();
    }

    private Payment payment(String method, String status) {
        Payment payment = Payment.builder().order(order).method(method).status(status).amount(money(300)).build();
        when(paymentRepository.findByOrderId(1L)).thenReturn(Optional.of(payment));
        return payment;
    }

    private void sync(ShopOrder... parts) {
        service.syncWithShopOrders(order, List.of(parts));
    }

    @Test
    void codIsPaidOnceEverythingIsFinishedForTheDeliveredPartOnly() {
        Payment payment = payment("COD", "PENDING");

        sync(part("DELIVERED", 100), part("CANCELLED", 200));

        assertEquals("SUCCESS", payment.getStatus());
        assertEquals(money(100), payment.getAmount());
        assertNull(payment.getRefundAmount());
    }

    @Test
    void unpaidFullyCancelledOrderNeedsNoPayment() {
        Payment payment = payment("COD", "PENDING");

        sync(part("CANCELLED", 100), part("CANCELLED", 200));

        assertEquals("CANCELLED", payment.getStatus());
    }

    @Test
    void cancellingPaidOrderRecordsTheRefund() {
        Payment payment = payment("MOCK_ONLINE", "SUCCESS");

        sync(part("CANCELLED", 100), part("PENDING", 200));
        assertEquals("PARTIAL_REFUND", payment.getStatus());
        assertEquals(money(100), payment.getRefundAmount());

        sync(part("CANCELLED", 100), part("CANCELLED", 200));
        assertEquals("REFUND_PENDING", payment.getStatus());
        assertEquals(money(300), payment.getRefundAmount());
    }

    private static ShopOrder received(String status, long subtotal) {
        ShopOrder shopOrder = part(status, subtotal);
        shopOrder.setPaymentReceivedAt(java.time.LocalDateTime.now());
        return shopOrder;
    }

    @Test
    void bankTransferIsPaidOnlyAfterEveryActiveShopReceivedItsPart() {
        Payment payment = payment("MOCK_ONLINE", "PENDING");

        sync(received("PENDING", 100), part("PENDING", 200));
        assertEquals("PENDING", payment.getStatus());

        sync(received("PENDING", 100), received("PENDING", 200));
        assertEquals("SUCCESS", payment.getStatus());
        assertEquals(money(300), payment.getAmount());
    }

    @Test
    void cancellingAParcelThatAlreadyReceivedMoneyRequiresARefund() {
        Payment payment = payment("MOCK_ONLINE", "PENDING");

        sync(received("CANCELLED", 100), part("CANCELLED", 200));

        assertEquals("REFUND_PENDING", payment.getStatus());
        assertEquals(money(100), payment.getRefundAmount());
    }

    @Test
    void refundForACancelledParcelIsKeptWhenTheRestIsPaid() {
        Payment payment = payment("MOCK_ONLINE", "PENDING");

        sync(received("CANCELLED", 100), received("PENDING", 200));

        assertEquals("PARTIAL_REFUND", payment.getStatus());
        assertEquals(money(100), payment.getRefundAmount());
        assertEquals(money(300), payment.getAmount());
    }

    @Test
    void codCannotBeCollectedForCancelledOrderOrTwice() {
        when(orderRepository.findByIdWithLock(1L)).thenReturn(Optional.of(order));
        Payment payment = payment("COD", "SUCCESS");
        assertThrows(BadRequestException.class, () -> service.markCodAsCollected(1L));

        payment.setStatus("PENDING");
        order.setStatus("CANCELLED");
        assertThrows(BadRequestException.class, () -> service.markCodAsCollected(1L));
        assertEquals("PENDING", payment.getStatus());
    }
}
