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

    @Autowired
    private com.novamart.service.QrImageService qrImageService;

    @Autowired
    private com.novamart.service.vietqr.BankDirectory bankDirectory;

    // Cho người bán tự xác nhận đã nhận tiền, CHỈ dùng khi thử nghiệm (mặc định tắt)
    @org.springframework.beans.factory.annotation.Value("${app.payment.manual-confirm:false}")
    private boolean manualConfirm;

    private final java.security.SecureRandom random = new java.security.SecureRandom();

    @Autowired
    private com.novamart.service.PricingService pricingService;

    @Autowired
    private com.novamart.service.NotificationService notificationService;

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

        // Chuyển khoản đi thẳng tới tài khoản của từng shop nên shop nào cũng phải có tài khoản
        if ("MOCK_ONLINE".equals(request.getPaymentMethod())) {
            for (CartItem item : cartItems) {
                Shop shop = item.getVariant().getProduct().getShop();
                if (!shop.acceptsTransfer()) {
                    throw new BadRequestException("Gian hàng \"" + shop.getName()
                            + "\" chưa nhận chuyển khoản. Vui lòng chọn thanh toán khi nhận hàng (COD).");
                }
            }
        }

        // Nhóm các dòng hàng theo từng Shop để tiến hành tách đơn
        Map<Shop, List<CartItem>> itemsByShop = cartItems.stream()
                .collect(Collectors.groupingBy(item -> item.getVariant().getProduct().getShop()));

        // Kiểm tra mã giảm giá trước khi tạo đơn
        BigDecimal cartSubtotal = subtotalOf(cartItems);
        String couponCode = com.novamart.service.PricingService.normalizeCode(request.getCouponCode());
        BigDecimal discount = couponCode.isEmpty()
                ? BigDecimal.ZERO
                : pricingService.discountFor(couponCode, customer.getId(), cartSubtotal, true);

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
        BigDecimal overallShipping = BigDecimal.ZERO;
        BigDecimal discountLeft = discount;
        int shopsLeft = itemsByShop.size();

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

            // Chia mã giảm cho từng kiện theo tỷ lệ tiền hàng; kiện cuối nhận phần lẻ để tổng khớp
            BigDecimal shopDiscount = --shopsLeft == 0
                    ? discountLeft
                    : discount.multiply(shopSubtotal).divide(cartSubtotal, 0, java.math.RoundingMode.DOWN);
            discountLeft = discountLeft.subtract(shopDiscount);
            BigDecimal shippingFee = pricingService.shippingFeeFor(shopSubtotal);

            savedShopOrder.setSubtotal(shopSubtotal);
            savedShopOrder.setDiscountAmount(shopDiscount);
            savedShopOrder.setShippingFee(shippingFee);
            // Mã giảm giá do sàn chịu, phí vận chuyển thuộc đơn vị giao hàng
            savedShopOrder.setSellerAmount(shopSubtotal);
            if ("MOCK_ONLINE".equals(request.getPaymentMethod())) {
                snapshotTransfer(savedShopOrder, shop, shopSubtotal.add(shippingFee).subtract(shopDiscount));
            }
            shopOrderRepository.save(savedShopOrder);

            overallSubtotal = overallSubtotal.add(shopSubtotal);
            overallShipping = overallShipping.add(shippingFee);
            notificationService.notify(shop.getOwner(),
                    "Bạn có đơn hàng mới " + shopOrderCode, "/seller-orders.html");
        }

        // Cập nhật tổng tiền đơn tổng
        BigDecimal grandTotal = overallSubtotal.add(overallShipping).subtract(discount);
        savedOrder.setSubtotal(overallSubtotal);
        savedOrder.setShippingTotal(overallShipping);
        savedOrder.setDiscountTotal(discount);
        savedOrder.setCouponCode(couponCode.isEmpty() ? null : couponCode);
        savedOrder.setGrandTotal(grandTotal);
        orderRepository.save(savedOrder);

        // 3. Khởi tạo bản ghi thanh toán (Payment)
        paymentService.createPayment(savedOrder.getId(), request.getPaymentMethod(), grandTotal);

        // 4. Xóa sạch giỏ hàng sau khi đặt thành công
        // Chỉ xóa đúng những dòng đã đặt
        cartItemRepository.deleteAll(cartItems);

        return mapToResponse(savedOrder);
    }

    private BigDecimal subtotalOf(List<CartItem> items) {
        return items.stream()
                .map(item -> item.getVariant().getPrice().multiply(BigDecimal.valueOf(item.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Override
    public Map<String, BigDecimal> quote(String customerEmail, String code) {
        User customer = userRepository.findByEmail(customerEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));
        List<CartItem> items = cartRepository.findByUserId(customer.getId())
                .map(cart -> cartItemRepository.findByCartId(cart.getId()))
                .orElse(List.of());

        BigDecimal subtotal = subtotalOf(items);
        BigDecimal shipping = items.stream()
                .collect(Collectors.groupingBy(item -> item.getVariant().getProduct().getShop().getId()))
                .values().stream()
                .map(group -> pricingService.shippingFeeFor(subtotalOf(group)))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        String couponCode = com.novamart.service.PricingService.normalizeCode(code);
        BigDecimal discount = couponCode.isEmpty()
                ? BigDecimal.ZERO
                : pricingService.discountFor(couponCode, customer.getId(), subtotal, false);

        return Map.of("subtotal", subtotal, "shipping", shipping, "discount", discount,
                "total", subtotal.add(shipping).subtract(discount));
    }

    @Override
    public Page<OrderResponse> getMyOrders(String customerEmail, Pageable pageable) {
        User customer = userRepository.findByEmail(customerEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));
        return orderRepository.findByCustomerIdOrderByCreatedAtDesc(customer.getId(), pageable)
                .map(this::mapToResponse);
    }

    @Override
    public Page<OrderResponse> getAllOrders(String status, Pageable pageable) {
        Page<Order> orders = status == null || status.isBlank()
                ? orderRepository.findAll(pageable)
                : orderRepository.findByStatus(status, pageable);
        return orders.map(this::mapToResponse);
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

        // Đơn thanh toán trực tuyến chưa trả tiền chỉ được hủy, chưa được xử lý hay giao
        if (!"CANCELLED".equals(newStatus) && isAwaitingPayment(shopOrder)) {
            throw new BadRequestException("Khách chưa thanh toán đơn này, chưa thể xử lý!");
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
        notificationService.notify(shopOrder.getOrder().getCustomer(),
                "Kiện hàng " + shopOrder.getShopOrderCode() + " chuyển sang trạng thái " + newStatus, "/orders.html");

        return mapToShopOrderResponse(updated);
    }

    @Override
    @Transactional
    public void cancelOrder(String userEmail, Long orderId, String reason) {
        com.novamart.dto.request.InputRules.requireMaxLength(reason, 500, "Lý do hủy");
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
            // Quản trị viên hủy thì người mua cũng phải được biết; người mua tự hủy thì không cần
            if (!isBuyer) {
                notificationService.notify(order.getCustomer(),
                        "Kiện hàng " + shopOrder.getShopOrderCode() + " đã bị hủy", "/orders.html");
            }
            notificationService.notify(shopOrder.getShop().getOwner(),
                    "Đơn hàng " + shopOrder.getShopOrderCode() + " đã bị hủy", "/seller-orders.html");
        }
        itemsByVariant(toCancel).forEach(item ->
                inventoryService.releaseStock(item.getVariant().getId(), item.getQuantity(), order.getId()));

        // Nếu đã có kiện giao xong thì đơn tổng là hoàn tất, không phải đã hủy
        updateParentOrderStatus(order);
    }

    @Override
    @Transactional
    public void cancelShopOrder(String userEmail, Long shopOrderId, String reason) {
        com.novamart.dto.request.InputRules.requireMaxLength(reason, 500, "Lý do hủy");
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
        // Báo cho phía còn lại
        if (!isBuyer) {
            notificationService.notify(shopOrder.getOrder().getCustomer(),
                    "Kiện hàng " + shopOrder.getShopOrderCode() + " đã bị hủy", "/orders.html");
        }
        if (!isSeller) {
            notificationService.notify(shopOrder.getShop().getOwner(),
                    "Đơn hàng " + shopOrder.getShopOrderCode() + " đã bị hủy", "/seller-orders.html");
        }
    }

    @Override
    @Transactional
    public OrderResponse.ShopOrderResponse confirmPaymentReceived(String sellerEmail, Long shopOrderId) {
        User seller = userRepository.findByEmail(sellerEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));
        // Chưa phải xác nhận từ ngân hàng nên chỉ dùng được khi bật chế độ thử nghiệm
        if (!manualConfirm) {
            throw new BadRequestException("Xác nhận thủ công đang tắt, chỉ dùng trong môi trường thử nghiệm!");
        }
        ShopOrder shopOrder = findShopOrderForUpdate(shopOrderId);

        // Chỉ chủ gian hàng mới biết tiền đã vào tài khoản của mình hay chưa
        if (!shopOrder.getShop().getOwner().getId().equals(seller.getId())) {
            throw new BadRequestException("Bạn không có quyền cập nhật trạng thái đơn hàng của gian hàng khác!");
        }
        if ("CANCELLED".equals(shopOrder.getStatus()) || !isAwaitingPayment(shopOrder)) {
            throw new BadRequestException("Đơn hàng này không chờ xác nhận chuyển khoản!");
        }

        shopOrder.setPaymentReceivedAt(java.time.LocalDateTime.now());
        shopOrder.setPaymentSource("MANUAL_TEST");
        ShopOrder updated = shopOrderRepository.save(shopOrder);
        // Cập nhật đơn tổng và thanh toán (đủ tiền mọi kiện thì đơn đã thanh toán)
        updateParentOrderStatus(shopOrder.getOrder());
        notificationService.notify(shopOrder.getOrder().getCustomer(),
                "Gian hàng đã nhận được tiền cho kiện " + shopOrder.getShopOrderCode() + " (xác nhận thủ công)", "/orders.html");
        return mapToShopOrderResponse(updated);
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

    // MOCK_ONLINE là mã cũ của phương thức chuyển khoản, giữ lại để không phải đổi dữ liệu đã có
    private boolean isAwaitingPayment(ShopOrder shopOrder) {
        return shopOrder.getPaymentReceivedAt() == null && paymentRepository.findByOrderId(shopOrder.getOrder().getId())
                .filter(payment -> "MOCK_ONLINE".equals(payment.getMethod()) && "PENDING".equals(payment.getStatus()))
                .isPresent();
    }

    // Chụp lại nơi nhận tiền, số tiền và nội dung riêng của đơn tại thời điểm đặt hàng
    private void snapshotTransfer(ShopOrder shopOrder, Shop shop, BigDecimal amount) {
        shopOrder.setTransferBankCode(shop.getBankCode());
        shopOrder.setTransferAccountNumber(shop.getBankAccountNumber());
        shopOrder.setTransferAccountName(shop.getBankAccountName());
        shopOrder.setTransferAccountType(shop.getBankAccountType());
        shopOrder.setTransferAmount(amount);
        shopOrder.setTransferContent(newTransferContent());
    }

    // Mã ngắn không dấu để ngân hàng ít cắt bớt; bỏ các ký tự dễ nhìn nhầm
    private String newTransferContent() {
        String alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder content = new StringBuilder("NM");
        for (int i = 0; i < 10; i++) {
            content.append(alphabet.charAt(random.nextInt(alphabet.length())));
        }
        return content.toString();
    }

    // Mã QR chỉ sinh từ dữ liệu đã chụp trong đơn, không đọc lại tài khoản hiện tại của shop
    private OrderResponse.BankTransfer transferFor(ShopOrder shopOrder) {
        if (shopOrder.getTransferAccountNumber() == null || shopOrder.isTransferDisabled()) {
            return null;
        }
        String payload = com.novamart.service.vietqr.VietQrCodec.build(shopOrder.getTransferBankCode(),
                shopOrder.getTransferAccountNumber(), shopOrder.getTransferAccountType(),
                shopOrder.getTransferAmount(), shopOrder.getTransferContent());
        return OrderResponse.BankTransfer.builder()
                .bankName(bankDirectory.nameOf(shopOrder.getTransferBankCode()))
                .accountNumber(shopOrder.getTransferAccountNumber())
                .accountName(shopOrder.getTransferAccountName())
                .amount(shopOrder.getTransferAmount())
                .content(shopOrder.getTransferContent())
                .qrImage(qrImageService.toDataUri(payload))
                .build();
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
                .customerEmail(order.getCustomer().getEmail())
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

        boolean awaiting = !"CANCELLED".equals(shopOrder.getStatus()) && isAwaitingPayment(shopOrder);
        return OrderResponse.ShopOrderResponse.builder()
                .shopOrderId(shopOrder.getId())
                .awaitingPayment(awaiting)
                .paymentReceived(shopOrder.getPaymentReceivedAt() != null)
                .paymentSource(shopOrder.getPaymentSource())
                .manualConfirmAllowed(awaiting && manualConfirm)
                .transfer(awaiting ? transferFor(shopOrder) : null)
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
