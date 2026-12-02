package com.novamart.service.impl;

import com.novamart.dto.response.PaymentResponse;
import com.novamart.entity.Order;
import com.novamart.entity.Payment;
import com.novamart.entity.RoleName;
import com.novamart.entity.ShopOrder;
import com.novamart.entity.User;
import com.novamart.exception.BadRequestException;
import com.novamart.exception.ResourceNotFoundException;
import com.novamart.repository.OrderRepository;
import com.novamart.repository.PaymentRepository;
import com.novamart.repository.UserRepository;
import com.novamart.service.PaymentService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Service
public class PaymentServiceImpl implements PaymentService {

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private UserRepository userRepository;

    @Override
    @Transactional
    public Payment createPayment(Long orderId, String method, BigDecimal amount) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng"));

        Payment payment = Payment.builder()
                .order(order)
                .method(method)
                .status("PENDING")
                .amount(amount)
                .build();

        return paymentRepository.save(payment);
    }

    @Override
    @Transactional
    public PaymentResponse markCodAsCollected(Long orderId) {
        Order order = orderRepository.findByIdWithLock(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng"));

        Payment payment = paymentRepository.findByOrderId(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thông tin thanh toán"));

        if (!"COD".equals(payment.getMethod())) {
            throw new BadRequestException("Phương thức thanh toán của đơn hàng không phải là COD!");
        }

        requirePayable(order, payment);

        payment.setStatus("SUCCESS");
        payment.setPaidAt(LocalDateTime.now());
        payment.setProviderReference("COD-COLLECTED-" + System.currentTimeMillis());
        Payment savedPayment = paymentRepository.save(payment);

        // Cập nhật trạng thái đơn hàng
        if ("PENDING".equals(order.getStatus())) {
            order.setStatus("PROCESSING");
            orderRepository.save(order);
        }

        return mapToResponse(savedPayment);
    }

    @Override
    @Transactional
    public PaymentResponse markRefunded(Long orderId) {
        orderRepository.findByIdWithLock(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng"));
        Payment payment = paymentRepository.findByOrderId(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thông tin thanh toán"));

        if (!"REFUND_PENDING".equals(payment.getStatus()) && !"PARTIAL_REFUND".equals(payment.getStatus())) {
            throw new BadRequestException("Đơn hàng này không có khoản tiền nào đang chờ hoàn!");
        }
        // amount là số tiền sàn còn giữ: trừ đi để lần hủy sau chỉ tính phần phát sinh thêm
        payment.setAmount(payment.getAmount().subtract(payment.getRefundAmount()));
        payment.setStatus("REFUNDED");
        return mapToResponse(paymentRepository.save(payment));
    }

    // Chỉ thu tiền một lần, và không thu cho đơn đã hủy
    private void requirePayable(Order order, Payment payment) {
        if ("CANCELLED".equals(order.getStatus())) {
            throw new BadRequestException("Đơn hàng đã hủy, không thể thanh toán!");
        }
        if (!"PENDING".equals(payment.getStatus())) {
            throw new BadRequestException("Đơn hàng này đã được thanh toán trước đó!");
        }
    }

    @Override
    @Transactional
    public void syncWithShopOrders(Order order, java.util.List<ShopOrder> shopOrders) {
        Payment payment = paymentRepository.findByOrderId(order.getId()).orElse(null);
        if (payment == null) {
            return;
        }

        // Giá trị một kiện = tiền hàng + phí ship - phần giảm giá của kiện đó
        BigDecimal cancelled = shopOrders.stream()
                .filter(so -> "CANCELLED".equals(so.getStatus()))
                .map(PaymentServiceImpl::valueOf)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        // Số tiền khách thực sự phải trả sau khi bỏ các kiện đã hủy
        BigDecimal payable = order.getGrandTotal().subtract(cancelled);
        boolean nothingLeft = payable.signum() <= 0;

        if ("PENDING".equals(payment.getStatus())) {
            // Chuyển khoản: kiện đã nhận tiền rồi mới bị hủy thì shop phải hoàn lại phần đó
            BigDecimal refundDue = shopOrders.stream()
                    .filter(so -> "CANCELLED".equals(so.getStatus()) && so.getPaymentReceivedAt() != null)
                    .map(PaymentServiceImpl::valueOf)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            if (nothingLeft) {
                if (refundDue.signum() > 0) {
                    payment.setAmount(refundDue);
                    payment.setRefundAmount(refundDue);
                    payment.setStatus("REFUND_PENDING");
                } else {
                    payment.setStatus("CANCELLED");
                }
            } else {
                payment.setAmount(payable);
                boolean allFinished = shopOrders.stream()
                        .allMatch(so -> "DELIVERED".equals(so.getStatus()) || "CANCELLED".equals(so.getStatus()));
                boolean allReceived = "MOCK_ONLINE".equals(payment.getMethod()) && shopOrders.stream()
                        .filter(so -> !"CANCELLED".equals(so.getStatus()))
                        .allMatch(so -> so.getPaymentReceivedAt() != null);
                // COD: giao xong hết nghĩa là đã thu tiền
                if (allFinished && "COD".equals(payment.getMethod())) {
                    payment.setStatus("SUCCESS");
                    payment.setPaidAt(LocalDateTime.now());
                    payment.setProviderReference("COD-DELIVERED-" + System.currentTimeMillis());
                } else if (allReceived) {
                    payment.setStatus(refundDue.signum() > 0 ? "PARTIAL_REFUND" : "SUCCESS");
                    if (refundDue.signum() > 0) {
                        payment.setAmount(payable.add(refundDue));
                        payment.setRefundAmount(refundDue);
                    }
                    payment.setPaidAt(LocalDateTime.now());
                    payment.setProviderReference("BANK-SELLER-" + System.currentTimeMillis());
                }
            }
        } else if (!"CANCELLED".equals(payment.getStatus())) {
            // Đã thu tiền: phần chênh lệch phải hoàn lại cho khách
            BigDecimal refund = payment.getAmount().subtract(payable.max(BigDecimal.ZERO));
            if (refund.signum() > 0) {
                payment.setRefundAmount(refund);
                payment.setStatus(nothingLeft ? "REFUND_PENDING" : "PARTIAL_REFUND");
            }
        }
        paymentRepository.save(payment);
    }

    private static BigDecimal valueOf(ShopOrder so) {
        return so.getSubtotal().add(orZero(so.getShippingFee())).subtract(orZero(so.getDiscountAmount()));
    }

    private static BigDecimal orZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private PaymentResponse mapToResponse(Payment payment) {
        return PaymentResponse.builder()
                .id(payment.getId())
                .orderId(payment.getOrder() != null ? payment.getOrder().getId() : null)
                .orderCode(payment.getOrder() != null ? payment.getOrder().getOrderCode() : null)
                .method(payment.getMethod())
                .status(payment.getStatus())
                .amount(payment.getAmount())
                .paidAt(payment.getPaidAt())
                .providerReference(payment.getProviderReference())
                .build();
    }
}
