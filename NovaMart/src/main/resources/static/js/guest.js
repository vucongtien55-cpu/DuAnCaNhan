/**
 * Thành phần dùng chung cho các trang Guest.
 * Cần api.js (escapeHtml, safeImageUrl, formatPrice) nạp trước.
 */

const ICON_IMAGE = '<svg width="40" height="40" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" aria-hidden="true"><rect x="3" y="4" width="18" height="16" rx="2"/><circle cx="9" cy="10" r="1.6"/><path d="m4 18 5-5 4 4 3-3 4 4"/></svg>';

// Phiên bản đang bán có giá thấp nhất: dùng để tính giá gạch ngang và phần trăm giảm
function cheapestVariant(product) {
    return (product.variants || []).filter(v => v.active)
        .sort((a, b) => a.price - b.price)[0];
}

function discountPercent(product) {
    const v = cheapestVariant(product);
    if (!v || !(v.compareAtPrice > v.price)) return 0;
    return Math.round((1 - v.price / v.compareAtPrice) * 100);
}

function isSoldOut(product) {
    const variants = (product.variants || []).filter(v => v.active);
    return variants.length > 0 && variants.every(v => v.stockAvailable <= 0);
}

function productCard(p) {
    const ranged = Number(p.maxPrice) > Number(p.minPrice);
    const url = `/product-detail.html?id=${Number(p.id)}`;
    const image = safeImageUrl(p.imageUrls && p.imageUrls[0], '');
    const discount = discountPercent(p);
    let flag = '';
    if (isSoldOut(p)) flag = '<span class="p-flag sold-out">Hết hàng</span>';
    else if (discount > 0) flag = `<span class="p-flag">-${discount}%</span>`;

    return `
        <a class="p-card" href="${url}">
            <div class="p-media">
                ${ICON_IMAGE}
                ${image ? `<img src="${image}" alt="" loading="lazy" onerror="this.remove()">` : ''}
                ${flag}
            </div>
            <div class="p-body">
                <div class="p-shop" data-no-i18n>${escapeHtml(p.shopName)}</div>
                <h3 class="p-name" data-no-i18n>${escapeHtml(p.name)}</h3>
                <div class="p-rating">${p.reviewCount > 0
                    ? `<span class="star">★</span> ${Number(p.averageRating).toFixed(1)} (${Number(p.reviewCount)})`
                    : ''}</div>
                <div class="p-price-row">
                    <span class="p-price">${priceText(p)}</span>
                    ${discount > 0 && !ranged ? `<span class="p-old">${formatPrice(cheapestVariant(p).compareAtPrice)}</span>` : ''}
                </div>
            </div>
        </a>
    `;
}
