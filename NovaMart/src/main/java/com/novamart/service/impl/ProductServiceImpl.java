package com.novamart.service.impl;

import com.novamart.dto.request.CreateProductRequest;
import com.novamart.dto.response.ProductResponse;
import com.novamart.entity.*;
import com.novamart.exception.BadRequestException;
import com.novamart.exception.ResourceNotFoundException;
import com.novamart.repository.*;
import com.novamart.service.ProductService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class ProductServiceImpl implements ProductService {

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductImageRepository productImageRepository;

    @Autowired
    private ProductVariantRepository variantRepository;

    @Autowired
    private InventoryRepository inventoryRepository;

    @Autowired
    private InventoryTransactionRepository transactionRepository;

    @Autowired
    private ShopRepository shopRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private com.novamart.service.NotificationService notificationService;

    @Autowired
    private com.novamart.repository.ReviewRepository reviewRepository;

    @Override
    public Page<ProductResponse> getActiveProducts(
            org.springframework.data.jpa.domain.Specification<Product> filter, Pageable pageable) {
        return productRepository.findAll(filter, pageable)
                .map(this::mapToResponse);
    }

    @Override
    public ProductResponse getProductById(Long productId) {
        // Công khai: sản phẩm bị ẩn hoặc thuộc shop không hoạt động coi như không tồn tại
        Product product = productRepository.findById(productId)
                .filter(found -> "ACTIVE".equals(found.getStatus()) && "ACTIVE".equals(found.getShop().getStatus()))
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy sản phẩm"));
        return mapToResponse(product);
    }

    @Override
    @Transactional
    public ProductResponse createProduct(String sellerEmail, CreateProductRequest request) {
        User seller = userRepository.findByEmail(sellerEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thông tin tài khoản"));

        // Lấy Shop của Seller và đảm bảo Shop đang hoạt động (ACTIVE)
        Shop shop = shopRepository.findByOwnerId(seller.getId())
                .orElseThrow(() -> new BadRequestException("Bạn chưa có gian hàng để đăng sản phẩm"));

        if (!"ACTIVE".equals(shop.getStatus())) {
            throw new BadRequestException("Gian hàng của bạn chưa được duyệt hoặc đang bị khóa!");
        }

        Category category = categoryRepository.findById(request.getCategoryId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy danh mục"));

        String slug = generateSlug(request.getName());

        // 1. Tạo sản phẩm gốc
        Product product = Product.builder()
                .shop(shop)
                .category(category)
                .name(request.getName())
                .slug(slug)
                .description(request.getDescription())
                .status("ACTIVE")
                .build();
        Product savedProduct = productRepository.save(product);

        // 2. Lưu danh sách ảnh sản phẩm
        saveImages(savedProduct, request.getImageUrls());

        // 3. Lưu biến thể và khởi tạo bản ghi kho hàng (Inventory) tương ứng
        for (CreateProductRequest.VariantRequest vReq : request.getVariants()) {
            addVariant(savedProduct, vReq, seller);
        }

        return mapToResponse(savedProduct);
    }

    @Override
    @Transactional
    public ProductResponse updateProduct(String sellerEmail, Long productId, CreateProductRequest request) {
        User seller = userRepository.findByEmail(sellerEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản"));
        Product product = findOwnProduct(seller, productId);
        if (!"ACTIVE".equals(product.getShop().getStatus())) {
            throw new BadRequestException("Gian hàng của bạn chưa được duyệt hoặc đang bị khóa!");
        }
        Category category = categoryRepository.findById(request.getCategoryId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy danh mục"));

        long distinctSkus = request.getVariants().stream().map(CreateProductRequest.VariantRequest::getSku).distinct().count();
        if (distinctSkus != request.getVariants().size()) {
            throw new BadRequestException("Mã SKU trong danh sách biến thể bị trùng nhau!");
        }

        product.setCategory(category);
        product.setName(request.getName());
        product.setSlug(generateSlug(request.getName()));
        product.setDescription(request.getDescription());
        productRepository.save(product);

        productImageRepository.deleteByProductId(productId);
        saveImages(product, request.getImageUrls());

        List<ProductVariant> existing = variantRepository.findByProductId(productId);
        Set<Long> kept = new HashSet<>();
        for (CreateProductRequest.VariantRequest vReq : request.getVariants()) {
            // Tìm theo ID; biến thể mới trùng SKU với một biến thể đã ngừng bán thì bật lại biến thể đó
            ProductVariant variant = existing.stream()
                    .filter(v -> vReq.getId() != null ? v.getId().equals(vReq.getId()) : v.getSku().equals(vReq.getSku()))
                    .findFirst()
                    .orElse(null);
            if (variant == null) {
                if (vReq.getId() != null) {
                    throw new BadRequestException("Biến thể không thuộc sản phẩm này!");
                }
                addVariant(product, vReq, seller);
                continue;
            }
            if (!variant.getSku().equals(vReq.getSku()) && variantRepository.existsBySku(vReq.getSku())) {
                throw new BadRequestException("Mã SKU " + vReq.getSku() + " đã tồn tại trên hệ thống!");
            }
            variant.setSku(vReq.getSku());
            variant.setVariantName(vReq.getVariantName());
            variant.setImageUrl(blankToNull(vReq.getImageUrl()));
            variant.setPrice(vReq.getPrice());
            variant.setCompareAtPrice(vReq.getCompareAtPrice());
            variant.setActive(true);
            variantRepository.save(variant);
            kept.add(variant.getId());
        }

        // Không xóa hẳn vì đơn hàng và lịch sử kho còn tham chiếu
        existing.stream()
                .filter(v -> v.isActive() && !kept.contains(v.getId()))
                .forEach(v -> {
                    v.setActive(false);
                    variantRepository.save(v);
                });

        return mapToResponse(product);
    }

    @Override
    @Transactional
    public void deleteProduct(String sellerEmail, Long productId) {
        User seller = userRepository.findByEmail(sellerEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản"));
        Product product = findOwnProduct(seller, productId);
        product.setStatus("DELETED");
        productRepository.save(product);
    }

    private Product findOwnProduct(User seller, Long productId) {
        Product product = productRepository.findById(productId)
                .filter(found -> !"DELETED".equals(found.getStatus()))
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy sản phẩm"));
        if (!product.getShop().getOwner().getId().equals(seller.getId())) {
            throw new BadRequestException("Bạn không có quyền sửa sản phẩm của gian hàng khác!");
        }
        return product;
    }

    private void saveImages(Product product, List<String> imageUrls) {
        if (imageUrls == null) return;
        int order = 0;
        for (String imageUrl : imageUrls) {
            productImageRepository.save(ProductImage.builder()
                    .product(product)
                    .imageUrl(imageUrl)
                    .isPrimary(order == 0) // Ảnh đầu tiên làm ảnh chính
                    .displayOrder(order++)
                    .build());
        }
    }

    // Tạo biến thể mới kèm bản ghi kho
    private void addVariant(Product product, CreateProductRequest.VariantRequest vReq, User seller) {
        if (variantRepository.existsBySku(vReq.getSku())) {
            throw new BadRequestException("Mã SKU " + vReq.getSku() + " đã tồn tại trên hệ thống!");
        }

        ProductVariant savedVariant = variantRepository.save(ProductVariant.builder()
                .product(product)
                .sku(vReq.getSku())
                .variantName(vReq.getVariantName())
                .imageUrl(blankToNull(vReq.getImageUrl()))
                .price(vReq.getPrice())
                .compareAtPrice(vReq.getCompareAtPrice())
                .active(true)
                .build());

        // Khởi tạo số lượng kho ban đầu
        inventoryRepository.save(Inventory.builder()
                .variant(savedVariant)
                .quantityAvailable(vReq.getInitialStock())
                .quantityReserved(0)
                .build());

        // Ghi lịch sử biến động kho ban đầu nếu có tồn kho khởi tạo
        if (vReq.getInitialStock() > 0) {
            transactionRepository.save(InventoryTransaction.builder()
                    .variant(savedVariant)
                    .changeQuantity(vReq.getInitialStock())
                    .transactionType("RESTOCK")
                    .referenceType("INITIAL")
                    .note("Khởi tạo tồn kho ban đầu khi tạo sản phẩm")
                    .createdBy(seller)
                    .build());
        }
    }

    @Override
    public Page<ProductResponse> getMyShopProducts(String sellerEmail, Pageable pageable) {
        User seller = userRepository.findByEmail(sellerEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản"));
        Shop shop = shopRepository.findByOwnerId(seller.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy gian hàng"));

        return productRepository.findByShopIdAndStatusNot(shop.getId(), "DELETED", pageable)
                .map(this::mapToResponse);
    }

    @Override
    @Transactional
    public ProductResponse updateProductStatus(String sellerEmail, Long productId, String status, String note) {
        com.novamart.dto.request.InputRules.requireMaxLength(note, 500, "Lý do từ chối");
        User seller = userRepository.findByEmail(sellerEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản"));

        Product product = productRepository.findById(productId)
                .filter(found -> !"DELETED".equals(found.getStatus()))
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy sản phẩm"));

        boolean isAdmin = seller.getRoles().stream().anyMatch(r -> r.getName() == RoleName.ROLE_ADMIN);
        boolean isOwner = product.getShop().getOwner().getId().equals(seller.getId());

        // Chống lỗ hổng IDOR: Chỉ chủ gian hàng hoặc Admin mới có quyền cập nhật trạng thái sản phẩm
        if (!isOwner && !isAdmin) {
            throw new BadRequestException("Bạn không có quyền thay đổi trạng thái sản phẩm của gian hàng khác!");
        }

        // REJECTED là quyết định kiểm duyệt: chỉ Admin đặt và gỡ
        Set<String> allowed = isAdmin
                ? Set.of("DRAFT", "ACTIVE", "INACTIVE", "REJECTED")
                : Set.of("DRAFT", "ACTIVE", "INACTIVE");
        if (!allowed.contains(status)) {
            throw new BadRequestException("Trạng thái sản phẩm không hợp lệ!");
        }
        if (!isAdmin && "REJECTED".equals(product.getStatus())) {
            throw new BadRequestException("Sản phẩm đã bị từ chối kiểm duyệt, vui lòng liên hệ quản trị viên!");
        }
        product.setStatus(status);
        // Lý do chỉ có nghĩa khi đang bị từ chối
        product.setApprovalNote("REJECTED".equals(status) ? note : null);
        if ("REJECTED".equals(status)) {
            notificationService.notify(product.getShop().getOwner(),
                    "Sản phẩm \"" + product.getName() + "\" bị từ chối" + (note == null ? "" : ": " + note),
                    "/seller-products.html");
        }
        return mapToResponse(productRepository.save(product));
    }

    @Override
    public Page<ProductResponse> getAllProducts(String keyword, String status, Pageable pageable) {
        org.springframework.data.jpa.domain.Specification<Product> filter = (root, query, cb) -> {
            List<jakarta.persistence.criteria.Predicate> where = new ArrayList<>();
            where.add(cb.notEqual(root.get("status"), "DELETED"));
            if (status != null && !status.isBlank()) {
                where.add(cb.equal(root.get("status"), status));
            }
            if (keyword != null && !keyword.isBlank()) {
                where.add(cb.like(cb.lower(root.get("name")), "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%"));
            }
            return cb.and(where.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        return productRepository.findAll(filter, pageable).map(this::mapToResponse);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private ProductResponse mapToResponse(Product product) {
        List<ProductImage> images = productImageRepository.findByProductIdOrderByDisplayOrderAsc(product.getId());
        List<String> imageUrls = images.stream().map(ProductImage::getImageUrl).collect(Collectors.toList());

        // Biến thể đã ngừng bán không hiển thị
        List<ProductVariant> variants = variantRepository.findByProductId(product.getId()).stream()
                .filter(ProductVariant::isActive)
                .collect(Collectors.toList());

        // Tính giá nhỏ nhất và lớn nhất trong các biến thể để hiển thị khoảng giá
        BigDecimal minPrice = variants.stream().map(ProductVariant::getPrice).min(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        BigDecimal maxPrice = variants.stream().map(ProductVariant::getPrice).max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);

        List<ProductResponse.VariantResponse> vResponses = variants.stream().map(v -> {
            Inventory inv = inventoryRepository.findByVariantId(v.getId()).orElse(null);
            int stock = inv != null ? inv.getQuantityAvailable() : 0;
            return ProductResponse.VariantResponse.builder()
                    .id(v.getId())
                    .sku(v.getSku())
                    .variantName(v.getVariantName())
                    .imageUrl(v.getImageUrl())
                    .price(v.getPrice())
                    .compareAtPrice(v.getCompareAtPrice())
                    .active(v.isActive())
                    .stockAvailable(stock)
                    .build();
        }).collect(Collectors.toList());

        Double rating = reviewRepository.averageRating(product.getId());

        return ProductResponse.builder()
                .averageRating(rating == null ? 0 : Math.round(rating * 10) / 10.0)
                .reviewCount(reviewRepository.countByProductId(product.getId()))
                .id(product.getId())
                .shopId(product.getShop().getId())
                .shopName(product.getShop().getName())
                .categoryId(product.getCategory().getId())
                .categoryName(product.getCategory().getName())
                .name(product.getName())
                .slug(product.getSlug())
                .description(product.getDescription())
                .status(product.getStatus())
                .approvalNote(product.getApprovalNote())
                .minPrice(minPrice)
                .maxPrice(maxPrice)
                .imageUrls(imageUrls)
                .variants(vResponses)
                .build();
    }

    private String generateSlug(String input) {
        if (input == null) return "";
        // Xử lý chữ đ và Đ trước khi chuẩn hóa Unicode NFD
        String normalized = input.replace("đ", "d").replace("Đ", "D");
        String nowhitespace = Pattern.compile("[\\s+]").matcher(normalized).replaceAll("-");
        String decomposed = Normalizer.normalize(nowhitespace, Normalizer.Form.NFD);
        String slug = Pattern.compile("[^\\w-]").matcher(decomposed).replaceAll("");
        return slug.toLowerCase(Locale.ENGLISH).replaceAll("-+", "-");
    }
}
