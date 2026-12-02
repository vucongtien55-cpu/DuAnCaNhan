package com.novamart.service.impl;

import com.novamart.dto.request.ApplyShopRequest;
import com.novamart.dto.response.ShopResponse;
import com.novamart.entity.Role;
import com.novamart.entity.RoleName;
import com.novamart.entity.Shop;
import com.novamart.entity.User;
import com.novamart.exception.BadRequestException;
import com.novamart.exception.ResourceNotFoundException;
import com.novamart.repository.RoleRepository;
import com.novamart.repository.ShopRepository;
import com.novamart.repository.UserRepository;
import com.novamart.service.ShopService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class ShopServiceImpl implements ShopService {

    @Autowired
    private ShopRepository shopRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Override
    @Transactional
    public ShopResponse applyShop(String userEmail, ApplyShopRequest request) {
        User user = getUserByEmail(userEmail);

        // Quy tắc nghiệp vụ: Mỗi người dùng chỉ được đăng ký tối đa 1 Shop trong phiên bản MVP.
        // Hồ sơ bị từ chối được sửa và gửi lại trên chính bản ghi cũ.
        Shop existing = shopRepository.findByOwnerId(user.getId()).orElse(null);
        if (existing != null && !"REJECTED".equals(existing.getStatus())) {
            throw new BadRequestException("Tài khoản của bạn đã gửi yêu cầu hoặc đang sở hữu gian hàng!");
        }

        boolean keepsName = existing != null && existing.getName().equals(request.getName());
        if (!keepsName && shopRepository.existsByName(request.getName())) {
            throw new BadRequestException("Tên gian hàng này đã được đăng ký!");
        }

        String slug = generateSlug(request.getName());
        boolean keepsSlug = existing != null && existing.getSlug().equals(slug);
        if (!keepsSlug && shopRepository.existsBySlug(slug)) {
            throw new BadRequestException("Đường dẫn (slug) của tên gian hàng này đã bị trùng lặp, vui lòng chọn tên khác!");
        }

        Shop shop = existing != null ? existing : Shop.builder().owner(user).build();
        shop.setName(request.getName());
        shop.setSlug(slug);
        shop.setDescription(request.getDescription());
        shop.setLogoUrl(request.getLogoUrl());
        shop.setContactPhone(request.getContactPhone());
        shop.setStatus("PENDING"); // Trạng thái chờ Admin duyệt
        shop.setAdminNote(null);

        return mapToResponse(shopRepository.save(shop));
    }

    @Override
    public ShopResponse getMyShop(String userEmail) {
        User user = getUserByEmail(userEmail);
        Shop shop = shopRepository.findByOwnerId(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Bạn chưa sở hữu gian hàng nào"));
        return mapToResponse(shop);
    }

    @Autowired
    private com.novamart.repository.ShopOrderRepository shopOrderRepository;

    @Autowired
    private com.novamart.repository.ProductRepository productRepository;

    @Autowired
    private com.novamart.repository.InventoryRepository inventoryRepository;

    @Autowired
    private com.novamart.service.NotificationService notificationService;

    @Override
    public com.novamart.dto.response.SellerStatsResponse getMyStats(String userEmail) {
        Shop shop = shopRepository.findByOwnerId(getUserByEmail(userEmail).getId())
                .orElseThrow(() -> new ResourceNotFoundException("Bạn chưa sở hữu gian hàng nào"));
        return new com.novamart.dto.response.SellerStatsResponse(
                shopOrderRepository.sumDeliveredRevenue(shop.getId()),
                shopOrderRepository.countByShopIdAndStatusIn(shop.getId(),
                        List.of("PENDING", "CONFIRMED", "PROCESSING")),
                productRepository.countByShopIdAndStatus(shop.getId(), "ACTIVE"),
                // Dưới 5 sản phẩm là cần bổ sung
                inventoryRepository.countLowStock(shop.getId(), 5));
    }

    @Override
    public ShopResponse getShopBySlug(String slug) {
        return toPublicResponse(shopRepository.findBySlug(slug));
    }

    @Override
    public ShopResponse getShopById(Long shopId) {
        return toPublicResponse(shopRepository.findById(shopId));
    }

    @Override
    @Transactional
    public ShopResponse updateMyShop(String userEmail, com.novamart.dto.request.UpdateShopRequest request) {
        Shop shop = shopRepository.findByOwnerId(getUserByEmail(userEmail).getId())
                .orElseThrow(() -> new ResourceNotFoundException("Bạn chưa sở hữu gian hàng nào"));
        if (!"ACTIVE".equals(shop.getStatus())) {
            throw new BadRequestException("Gian hàng của bạn chưa được duyệt hoặc đang bị khóa!");
        }
        shop.setDescription(request.getDescription());
        shop.setLogoUrl(request.getLogoUrl());
        shop.setContactPhone(request.getContactPhone());
        return mapToResponse(shopRepository.save(shop));
    }

    // Trang công khai: chỉ gian hàng đang hoạt động, không lộ thông tin nội bộ
    private ShopResponse toPublicResponse(java.util.Optional<Shop> found) {
        Shop shop = found
                .filter(candidate -> "ACTIVE".equals(candidate.getStatus()))
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy gian hàng"));
        ShopResponse response = mapToResponse(shop);
        response.setOwnerId(null);
        response.setAdminNote(null);
        return response;
    }

    @Override
    public List<ShopResponse> getShopsByStatus(String status) {
        return shopRepository.findByStatus(status)
                .stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public ShopResponse approveShop(Long shopId) {
        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy gian hàng"));

        // Duyệt hồ sơ mới, hoặc mở lại gian hàng đang bị khóa
        if (!"PENDING".equals(shop.getStatus()) && !"SUSPENDED".equals(shop.getStatus())) {
            throw new BadRequestException("Gian hàng không ở trạng thái chờ duyệt hoặc tạm khóa!");
        }

        shop.setStatus("ACTIVE");
        shop.setAdminNote(null);
        shop.setApprovedAt(LocalDateTime.now());

        // Phê duyệt thành công: Tự động bổ sung vai trò ROLE_SELLER cho chủ tài khoản
        User owner = shop.getOwner();
        Role sellerRole = roleRepository.findByName(RoleName.ROLE_SELLER)
                .orElseGet(() -> roleRepository.save(Role.builder()
                        .name(RoleName.ROLE_SELLER)
                        .displayName("Người bán hàng")
                        .description("Tài khoản có quyền đăng bán sản phẩm")
                        .build()));
        owner.getRoles().add(sellerRole);
        userRepository.save(owner);
        notificationService.notify(owner, "Gian hàng \"" + shop.getName() + "\" đã được duyệt", "/seller-dashboard.html");

        return mapToResponse(shopRepository.save(shop));
    }

    @Override
    @Transactional
    public ShopResponse rejectShop(Long shopId, String reason) {
        com.novamart.dto.request.InputRules.requireMaxLength(reason, 500, "Lý do từ chối");
        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy gian hàng"));

        if (!"PENDING".equals(shop.getStatus())) {
            throw new BadRequestException("Chỉ từ chối được hồ sơ đang chờ duyệt. Gian hàng đang hoạt động hãy dùng khóa shop.");
        }
        shop.setStatus("REJECTED");
        shop.setAdminNote(reason);
        notificationService.notify(shop.getOwner(), "Hồ sơ gian hàng bị từ chối: " + reason, "/seller-apply.html");
        return mapToResponse(shopRepository.save(shop));
    }

    @Override
    @Transactional
    public ShopResponse suspendShop(Long shopId, String reason) {
        com.novamart.dto.request.InputRules.requireMaxLength(reason, 500, "Lý do khóa");
        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy gian hàng"));

        if (!"ACTIVE".equals(shop.getStatus())) {
            throw new BadRequestException("Chỉ khóa được gian hàng đang hoạt động!");
        }
        shop.setStatus("SUSPENDED");
        shop.setAdminNote(reason);
        notificationService.notify(shop.getOwner(), "Gian hàng bị tạm khóa: " + reason, "/seller-apply.html");
        return mapToResponse(shopRepository.save(shop));
    }

    private User getUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));
    }

    private ShopResponse mapToResponse(Shop shop) {
        return ShopResponse.builder()
                .id(shop.getId())
                .ownerId(shop.getOwner().getId())
                .name(shop.getName())
                .slug(shop.getSlug())
                .description(shop.getDescription())
                .logoUrl(shop.getLogoUrl())
                .contactPhone(shop.getContactPhone())
                .status(shop.getStatus())
                .adminNote(shop.getAdminNote())
                .approvedAt(shop.getApprovedAt())
                .build();
    }

    private String generateSlug(String input) {
        if (input == null) return "";
        String normalized = input.replace("đ", "d").replace("Đ", "D");
        String nowhitespace = Pattern.compile("[\\s+]").matcher(normalized).replaceAll("-");
        String decomposed = Normalizer.normalize(nowhitespace, Normalizer.Form.NFD);
        String slug = Pattern.compile("[^\\w-]").matcher(decomposed).replaceAll("");
        return slug.toLowerCase(Locale.ENGLISH).replaceAll("-+", "-");
    }
}