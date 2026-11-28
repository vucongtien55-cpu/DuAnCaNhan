package com.novamart.service.impl;

import com.novamart.dto.request.CheckoutRequest;
import com.novamart.dto.response.OrderResponse;
import com.novamart.entity.*;
import com.novamart.exception.BadRequestException;
import com.novamart.exception.ResourceNotFoundException;
import com.novamart.repository.*;
import com.novamart.service.InventoryService;
import com.novamart.service.OrderService;
import com.novamart.service.PaymentService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class OrderServiceImpl implements OrderService {

    // Người bán chỉ được đi từng bước theo thứ tự này, hoặc hủy khi đơn chưa kết thúc
    private static final Map<String, String> NEXT_STATUS = Map.of(
            "PENDING", "CONFIRMED",
            "CONFIRMED", "PROCESSING",
            "PROCESSING", "SHIPPING",
            "SHIPPING", "DELIVERED");

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private ShopOrderRepository shopOrderRepository;

    @Autowired
    private OrderItemRepository orderItemRepository;

    @Autowired
    private CartRepository cartRepository;

    @Autowired
    private CartItemRepository cartItemRepository;

    @Autowired
    private AddressRepository addressRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ShopRepository shopRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private InventoryService inventoryService;

    @Autowired
    private PaymentService paymentService;

    @Override
    @Transactional // Đảm bảo toàn bộ luồng Checkout là một Transaction nguyên tử
    public OrderResponse checkout(String customerEmail, CheckoutRequest request) {
        User customer = userRepository.findByEmail(customerEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));

        Address address = addressRepository.findByIdAndUserId(request.getAddressId(), customer.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy địa chỉ giao hàng"));

        // Khóa giỏ trước khi đọc: lần đặt thứ hai phải chờ, sau đó thấy giỏ đã trống
        Cart cart = cartRepository.findByUserIdWithLock(customer.getId())
                .orElseThrow(() -> new BadRequestException("Giỏ hàng của bạn đang trống"));

        // Sắp theo ID biến thể để các đơn đồng thời khóa kho cùng thứ tự, tránh deadlock
        List<CartItem> cartItems = new ArrayList<>(cartItemRepository.findByCartId(cart.getId()));
        cartItems.sort(Comparator.comparing(item -> item.getVariant().getId()));
        if (cartItems.isEmpty()) {
            throw new BadRequestException("Giỏ hàng của bạn đang trống!");
        }

        // Sản phẩm có thể đã bị ẩn hoặc shop bị khóa sau khi khách bỏ vào giỏ
        for (CartItem item : cartItems) {
            ProductVariant variant = item.getVariant();
            Product product = variant.getProduct();
            // Giỏ có thể chứa hàng của chính mình nếu được duyệt shop sau khi thêm
            if (product.getShop().getOwner().getId().equals(customer.getId())) {
                throw new BadRequestException("Bạn không thể mua sản phẩm của chính gian hàng mình!");
            }
            if (!variant.isActive() || !"ACTIVE".equals(product.getStatus())
                    || !"ACTIVE".equals(product.getShop().getStatus())) {
                throw new BadRequestException("Sản phẩm \"" + product.getName()
                        + "\" hiện không còn bán. Vui lòng xóa khỏi giỏ hàng.");
            }
        }

        // Nhóm các dòng hàng theo từng Shop để tiến hành tách đơn
        Map<Shop, List<CartItem>> itemsByShop = cartItems.stream()
                .collect(Collectors.groupingBy(item -> item.getVariant().getProduct().getShop()));

        String fullAddressText = String.format("%s, %s, %s, %s",
                address.getDetail(), address.getWard(), address.getDistrict(), address.getProvince());

        String orderCode = "ORD-" + System.currentTimeMillis() + "-" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();

        // 1. Khởi tạo Đơn hàng tổng (Order)
        Order order = Order.builder()
                .orderCode(orderCode)
                .customer(customer)
                .recipientName(address.getRecipientName())
                .recipientPhone(address.getRecipientPhone())
                .shippingAddress(fullAddressText)
                .subtotal(BigDecimal.ZERO)
                .discountTotal(BigDecimal.ZERO)
                .shippingTotal(BigDecimal.ZERO)
                .grandTotal(BigDecimal.ZERO)
                .status("PENDING")
                .note(request.getNote())
                .build();
        Order savedOrder = orderRepository.save(order);

        BigDecimal overallSubtotal = BigDecimal.ZERO;

        // Giữ chỗ tồn kho trong transaction (có Pessimistic Lock)
        for (CartItem ci : cartItems) {
            inventoryService.reserveStock(ci.getVariant().getId(), ci.getQuantity(), savedOrder.getId());
        }

        // 2. Tách đơn con (ShopOrder) và tạo dòng sản phẩm chi tiết (OrderItem) cho từng Shop
        for (Map.Entry<Shop, List<CartItem>> entry : itemsByShop.entrySet()) {
            Shop shop = entry.getKey();
            List<CartItem> shopCartItems = entry.getValue();

            BigDecimal shopSubtotal = BigDecimal.ZERO;
            String shopOrderCode = orderCode + "-S" + shop.getId();

            ShopOrder shopOrder = ShopOrder.builder()
                    .order(savedOrder)
                    .shop(shop)
                    .shopOrderCode(shopOrderCode)
                    .subtotal(BigDecimal.ZERO)
                    .discountAmount(BigDecimal.ZERO)
                    .shippingFee(BigDecimal.ZERO)
                    .sellerAmount(BigDecimal.ZERO)
                    .status("PENDING")
                    .build();
            ShopOrder savedShopOrder = shopOrderRepository.save(shopOrder);

            for (CartItem ci : shopCartItems) {
                BigDecimal unitPrice = ci.getVariant().getPrice(); // Lấy giá từ DB
                BigDecimal lineTotal = unitPrice.multiply(BigDecimal.valueOf(ci.getQuantity()));
                shopSubtotal = shopSubtotal.add(lineTotal);

                // Snapshot lịch sử sản phẩm tại thời điểm đặt mua
                OrderItem orderItem = OrderItem.builder()
                        .shopOrder(savedShopOrder)
                        .variant(ci.getVariant())
                        .productNameSnapshot(ci.getVariant().getProduct().getName())
                        .variantSnapshot(ci.getVariant().getVariantName())
                        .skuSnapshot(ci.getVariant().getSku())
                        .unitPrice(unitPrice)
                        .quantity(ci.getQuantity())
                        .lineTotal(lineTotal)
                        .build();
                orderItemRepository.save(orderItem);
            }

            savedShopOrder.setSubtotal(shopSubtotal);
            savedShopOrder.setSellerAmount(shopSubtotal);
            shopOrderRepository.save(savedShopOrder);

            overallSubtotal = overallSubtotal.add(shopSubtotal);
        }

        // Cập nhật tổng tiền đơn tổng
        savedOrder.setSubtotal(overallSubtotal);
        savedOrder.setGrandTotal(overallSubtotal);
        orderRepository.save(savedOrder);

        // 3. Khởi tạo bản ghi thanh toán (Payment)
        paymentService.createPayment(savedOrder.getId(), request.getPaymentMethod(), overallSubtotal);

        // 4. Xóa sạch giỏ hàng sau khi đặt thành công
        // Chỉ xóa đúng những dòng đã đặt
        cartItemRepository.deleteAll(cartItems);

        return mapToResponse(savedOrder);
    }

    @Override
    public Page<OrderResponse> getMyOrders(String customerEmail, Pageable pageable) {
        User customer = userRepository.findByEmail(customerEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));
        return orderRepository.findByCustomerIdOrderByCreatedAtDesc(customer.getId(), pageable)
                .map(this::mapToResponse);
    }

    @Override
    public OrderResponse getOrderByCode(String customerEmail, String orderCode) {
        Order order = orderRepository.findByOrderCode(orderCode)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng"));

        User user = userRepository.findByEmail(customerEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));

        boolean isAdmin = user.getRoles().stream().anyMatch(r -> r.getName() == RoleName.ROLE_ADMIN);
        boolean isOwner = order.getCustomer().getId().equals(user.getId());

        // Chống lỗ hổng IDOR: Chỉ chủ đơn hàng hoặc Admin mới có quyền xem thông tin chi tiết
        if (!isOwner && !isAdmin) {
            throw new BadRequestException("Bạn không có quyền xem thông tin đơn hàng này!");
        }

        return mapToResponse(order);
    }

    @Override
    public Page<OrderResponse.ShopOrderResponse> getMyShopOrders(String sellerEmail, Pageable pageable) {
        User seller = userRepository.findByEmail(sellerEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));

        // Truy vấn trực tiếp Shop của Seller qua ShopRepository thay vì quét toàn bộ bảng shopOrderRepository.findAll()
        Shop shop = shopRepository.findByOwnerId(seller.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Bạn chưa sở hữu gian hàng nào"));

        return shopOrderRepository.findByShopIdOrderByCreatedAtDesc(shop.getId(), pageable)
                .map(this::mapToShopOrderResponse);
    }

    @Override
    @Transactional
    public OrderResponse.ShopOrderResponse updateShopOrderStatus(String sellerEmail, Long shopOrderId, String newStatus) {
        User seller = userRepository.findByEmail(sellerEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));

        ShopOrder shopOrder = findShopOrderForUpdate(shopOrderId);

        boolean isAdmin = seller.getRoles().stream().anyMatch(r -> r.getName() == RoleName.ROLE_ADMIN);
        boolean isShopOwner = shopOrder.getShop().getOwner().getId().equals(seller.getId());

        // Chống lỗ hổng IDOR: Chỉ chủ gian hàng của đơn con hoặc Admin mới được cập nhật trạng thái
        if (!isShopOwner && !isAdmin) {
            throw new BadRequestException("Bạn không có quyền cập nhật trạng thái đơn hàng của gian hàng khác!");
        }

        // Đã giao / đã hủy là trạng thái cuối: kho đã được xử lý, không cho đổi nữa
        if (isFinished(shopOrder)) {
            throw new BadRequestException("Đơn hàng đã kết thúc, không thể đổi trạng thái!");
        }
        if (!"CANCELLED".equals(newStatus) && !Objects.equals(NEXT_STATUS.get(shopOrder.getStatus()), newStatus)) {
            throw new BadRequestException("Không thể chuyển đơn hàng từ " + shopOrder.getStatus() + " sang trạng thái này!");
        }

        shopOrder.setStatus(newStatus);
        if ("CANCELLED".equals(newStatus)) {
            shopOrder.setCancelReason(isShopOwner ? "Người bán hủy đơn" : "Quản trị viên hủy đơn");
        }
        ShopOrder updated = shopOrderRepository.save(shopOrder);

        Long orderId = shopOrder.getOrder().getId();
        if ("CANCELLED".equals(newStatus)) {
            itemsByVariant(List.of(shopOrder)).forEach(item ->
                    inventoryService.releaseStock(item.getVariant().getId(), item.getQuantity(), orderId));
        } else if ("DELIVERED".equals(newStatus)) {
            itemsByVariant(List.of(shopOrder)).forEach(item ->
                    inventoryService.commitStock(item.getVariant().getId(), item.getQuantity(), orderId));
        }

        // Cập nhật trạng thái tổng thể của Đơn tổng nếu tất cả đơn con hoàn thành
        updateParentOrderStatus(shopOrder.getOrder());

        return mapToShopOrderResponse(updated);
    }

    @Override
    @Transactional
    public void cancelOrder(String userEmail, Long orderId, String reason) {
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));

        Order order = orderRepository.findByIdWithLock(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng"));

        boolean isBuyer = order.getCustomer().getId().equals(user.getId());
        boolean isAdmin = user.getRoles().stream().anyMatch(r -> r.getName() == RoleName.ROLE_ADMIN);

        // Chống lỗ hổng IDOR: Chỉ người đặt đơn hoặc Admin mới có quyền hủy toàn bộ đơn tổng
        if (!isBuyer && !isAdmin) {
            throw new BadRequestException("Bạn không có quyền hủy đơn hàng này!");
        }

        if ("COMPLETED".equals(order.getStatus()) || "CANCELLED".equals(order.getStatus())) {
            throw new BadRequestException("Không thể hủy đơn hàng ở trạng thái này!");
        }

        List<ShopOrder> toCancel = shopOrderRepository.findByOrderId(order.getId()).stream()
                .filter(shopOrder -> !isFinished(shopOrder))
                .collect(Collectors.toList());
        // Người mua không hủy được khi hàng đã giao cho vận chuyển
        if (!isAdmin && toCancel.stream().anyMatch(shopOrder -> "SHIPPING".equals(shopOrder.getStatus()))) {
            throw new BadRequestException("Đơn hàng có kiện đang được vận chuyển, không thể hủy!");
        }
        for (ShopOrder shopOrder : toCancel) {
            shopOrder.setStatus("CANCELLED");
            shopOrder.setCancelReason(reason);
            shopOrderRepository.save(shopOrder);
        }
        itemsByVariant(toCancel).forEach(item ->
                inventoryService.releaseStock(item.getVariant().getId(), item.getQuantity(), order.getId()));

        // Nếu đã có kiện giao xong thì đơn tổng là hoàn tất, không phải đã hủy
        updateParentOrderStatus(order);
    }

    @Override
    @Transactional
    public void cancelShopOrder(String userEmail, Long shopOrderId, String reason) {
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));

        ShopOrder shopOrder = findShopOrderForUpdate(shopOrderId);

        boolean isBuyer = shopOrder.getOrder().getCustomer().getId().equals(user.getId());
        boolean isSeller = shopOrder.getShop().getOwner().getId().equals(user.getId());
        boolean isAdmin = user.getRoles().stream().anyMatch(r -> r.getName() == RoleName.ROLE_ADMIN);

        // Chống lỗ hổng IDOR: Chỉ người mua, chủ Shop tương ứng hoặc Admin mới có quyền hủy đơn
        if (!isBuyer && !isSeller && !isAdmin) {
            throw new BadRequestException("Bạn không có quyền hủy đơn hàng này!");
        }

        if (isFinished(shopOrder)) {
            throw new BadRequestException("Không thể hủy đơn hàng ở trạng thái này!");
        }
        if (!isSeller && !isAdmin && "SHIPPING".equals(shopOrder.getStatus())) {
            throw new BadRequestException("Đơn hàng đang được vận chuyển, không thể hủy!");
        }

        shopOrder.setStatus("CANCELLED");
        shopOrder.setCancelReason(reason);
        shopOrderRepository.save(shopOrder);

        // Hoàn lại số lượng tồn kho đã giữ chỗ
        itemsByVariant(List.of(shopOrder)).forEach(item ->
                inventoryService.releaseStock(item.getVariant().getId(), item.getQuantity(), shopOrder.getOrder().getId()));

        updateParentOrderStatus(shopOrder.getOrder());
    }

    // Khóa đơn tổng rồi mới đọc đơn con, để trạng thái đọc được là mới nhất
    private ShopOrder findShopOrderForUpdate(Long shopOrderId) {
        Long orderId = shopOrderRepository.findOrderIdById(shopOrderId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng của Shop"));
        orderRepository.findByIdWithLock(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng"));
        return shopOrderRepository.findById(shopOrderId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng của Shop"));
    }

    private boolean isFinished(ShopOrder shopOrder) {
        return "DELIVERED".equals(shopOrder.getStatus()) || "CANCELLED".equals(shopOrder.getStatus());
    }

    // Các dòng hàng còn biến thể, sắp theo ID biến thể để khóa kho cùng một thứ tự
    private List<OrderItem> itemsByVariant(List<ShopOrder> shopOrders) {
        return shopOrders.stream()
                .flatMap(shopOrder -> orderItemRepository.findByShopOrderId(shopOrder.getId()).stream())
                .filter(item -> item.getVariant() != null)
                .sorted(Comparator.comparing(item -> item.getVariant().getId()))
                .collect(Collectors.toList());
    }

    private void updateParentOrderStatus(Order order) {
        List<ShopOrder> shopOrders = shopOrderRepository.findByOrderId(order.getId());
        boolean allFinished = !shopOrders.isEmpty() && shopOrders.stream().allMatch(this::isFinished);
        boolean anyDelivered = shopOrders.stream().anyMatch(so -> "DELIVERED".equals(so.getStatus()));

        // Mọi kiện đã kết thúc: có kiện giao được là hoàn tất (các kiện còn lại đã hủy), ngược lại là đã hủy
        if (allFinished) {
            order.setStatus(anyDelivered ? "COMPLETED" : "CANCELLED");
        } else {
            order.setStatus("PROCESSING");
        }
        orderRepository.save(order);
        paymentService.syncWithShopOrders(order, shopOrders);
    }

    private OrderResponse mapToResponse(Order order) {
        List<ShopOrder> shopOrders = shopOrderRepository.findByOrderId(order.getId());
        List<OrderResponse.ShopOrderResponse> shopOrderResponses = shopOrders.stream()
                .map(this::mapToShopOrderResponse)
                .collect(Collectors.toList());

        // Lấy thông tin thanh toán bổ sung cho OrderResponse
        Payment payment = paymentRepository.findByOrderId(order.getId()).orElse(null);
        String paymentMethod = payment != null ? payment.getMethod() : null;
        String paymentStatus = payment != null ? payment.getStatus() : null;

        return OrderResponse.builder()
                .orderId(order.getId())
                .orderCode(order.getOrderCode())
                .recipientName(order.getRecipientName())
                .recipientPhone(order.getRecipientPhone())
                .shippingAddress(order.getShippingAddress())
                .subtotal(order.getSubtotal())
                .discountTotal(order.getDiscountTotal())
                .shippingTotal(order.getShippingTotal())
                .grandTotal(order.getGrandTotal())
                .status(order.getStatus())
                .paymentMethod(paymentMethod)
                .paymentStatus(paymentStatus)
                .refundAmount(payment != null ? payment.getRefundAmount() : null)
                .note(order.getNote())
                .createdAt(order.getCreatedAt())
                .shopOrders(shopOrderResponses)
                .build();
    }

    private OrderResponse.ShopOrderResponse mapToShopOrderResponse(ShopOrder shopOrder) {
        List<OrderItem> items = orderItemRepository.findByShopOrderId(shopOrder.getId());
        List<OrderResponse.OrderItemResponse> itemResponses = items.stream().map(item ->
                OrderResponse.OrderItemResponse.builder()
                        .orderItemId(item.getId())
                        .productName(item.getProductNameSnapshot())
                        .variantName(item.getVariantSnapshot())
                        .sku(item.getSkuSnapshot())
                        .unitPrice(item.getUnitPrice())
                        .quantity(item.getQuantity())
                        .lineTotal(item.getLineTotal())
                        .build()
        ).collect(Collectors.toList());

        return OrderResponse.ShopOrderResponse.builder()
                .shopOrderId(shopOrder.getId())
                .shopOrderCode(shopOrder.getShopOrderCode())
                .shopId(shopOrder.getShop().getId())
                .shopName(shopOrder.getShop().getName())
                .subtotal(shopOrder.getSubtotal())
                .shippingFee(shopOrder.getShippingFee())
                .discountAmount(shopOrder.getDiscountAmount())
                .sellerAmount(shopOrder.getSellerAmount())
                .status(shopOrder.getStatus())
                .cancelReason(shopOrder.getCancelReason())
                .items(itemResponses)
                .build();
    }
}
