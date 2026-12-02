/**
 * NovaMart - khung chung của khu vực quản trị và Kênh người bán: menu bên trái và kiểm tra đăng nhập.
 * Trang người bán thêm data-panel="seller" vào <body>.
 * Cần api.js và navbar.js (toggleLanguage) nạp trước. Trang dùng <body class="admin">.
 */

const adminIcon = path => `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${path}</svg>`;

const ADMIN_MENU = [
    ['/admin-dashboard.html', 'Tổng quan', '<rect x="3" y="3" width="8" height="8" rx="1.5"/><rect x="13" y="3" width="8" height="5" rx="1.5"/><rect x="13" y="12" width="8" height="9" rx="1.5"/><rect x="3" y="15" width="8" height="6" rx="1.5"/>'],
    ['/admin-shops.html', 'Gian hàng', '<path d="M4 10v10h16V10"/><path d="M3 10 5 4h14l2 6a3 3 0 0 1-6 0 3 3 0 0 1-6 0 3 3 0 0 1-6 0z"/>'],
    ['/admin-products.html', 'Sản phẩm', '<path d="M21 8 12 3 3 8v8l9 5 9-5z"/><path d="m3 8 9 5 9-5M12 13v8"/>'],
    ['/admin-categories.html', 'Danh mục', '<path d="M3 6h6l2 3h10v10H3z"/>'],
    ['/admin-orders.html', 'Đơn hàng', '<path d="M6 3h12v18l-3-2-3 2-3-2-3 2z"/><path d="M9 8h6M9 12h6"/>'],
    ['/admin-users.html', 'Người dùng', '<circle cx="9" cy="8" r="4"/><path d="M2 21c0-4 3-6 7-6s7 2 7 6"/><path d="M17 4a4 4 0 0 1 0 8M22 20c0-3-2-5-4-5.5"/>'],
    ['/admin-bank-accounts.html', 'Tài khoản ngân hàng', '<path d="M3 9 12 4l9 5H3z"/><path d="M5 10v7M9 10v7M15 10v7M19 10v7M3 20h18"/>'],
    ['/admin-coupons.html', 'Mã giảm giá', '<path d="M3 8V5h18v3a3 3 0 0 0 0 6v5H3v-5a3 3 0 0 0 0-6z"/><path d="m9 15 6-6"/><circle cx="9.5" cy="9.5" r="1"/><circle cx="14.5" cy="14.5" r="1"/>']
];

const SELLER_MENU = [
    ['/seller-dashboard.html', 'Tổng quan', ADMIN_MENU[0][2]],
    ['/seller-products.html', 'Sản phẩm', ADMIN_MENU[2][2]],
    ['/seller-orders.html', 'Đơn hàng', ADMIN_MENU[4][2]],
    ['/seller-inventory.html', 'Tồn kho', ADMIN_MENU[3][2]]
];

const isSellerPanel = () => document.body.dataset.panel === 'seller';

function renderAdminLayout() {
    const seller = isSellerPanel();
    const menu = seller ? SELLER_MENU : ADMIN_MENU;
    const brand = `NovaMart <span>${seller ? 'Seller' : 'Admin'}</span>`;
    // Mục có con số đi kèm: gian hàng chờ duyệt (Admin), đơn cần xử lý (người bán)
    const countedPage = seller ? '/seller-orders.html' : '/admin-shops.html';
    const user = getUser() || {};
    const links = menu.map(([href, label, icon]) => `
        <a href="${href}" class="admin-link ${window.location.pathname === href ? 'active' : ''}">
            ${adminIcon(icon)}<span>${label}</span>
            ${href === countedPage ? '<span class="admin-count" id="menuCount" hidden></span>' : ''}
        </a>`).join('');

    document.body.insertAdjacentHTML('afterbegin', `
        <div class="admin-topbar">
            <button type="button" class="admin-menu-btn" aria-label="Mở menu" aria-expanded="false" onclick="toggleAdminMenu(this)">☰</button>
            <a href="/index.html" class="admin-brand" title="Về trang chủ">${brand}</a>
        </div>
        <aside class="admin-sidebar" id="adminSidebar">
            <a href="/index.html" class="admin-brand" title="Về trang chủ">${brand}</a>
            <a href="/index.html" class="admin-home">← Về trang chủ</a>
            <nav>${links}</nav>
            <div class="admin-side-foot">
                <div class="admin-user" data-no-i18n>${escapeHtml(user.fullName || user.email || '')}</div>
                <button type="button" class="admin-link" onclick="toggleLanguage()" data-no-i18n><span>🌐 ${currentLang === 'vi' ? 'English' : 'Tiếng Việt'}</span></button>
                <button type="button" class="admin-link" onclick="logout()"><span>Đăng xuất</span></button>
            </div>
        </aside>
    `);
    refreshPendingShopCount();
}

function toggleAdminMenu(button) {
    const open = document.getElementById('adminSidebar').classList.toggle('open');
    button.setAttribute('aria-expanded', String(open));
}

// Số gian hàng đang chờ duyệt hiện cạnh mục menu; gọi lại sau khi duyệt hoặc từ chối
async function refreshPendingShopCount() {
    const badge = document.getElementById('menuCount');
    if (!badge) return;
    try {
        const count = isSellerPanel()
            ? (await apiRequest('/seller/stats', 'GET', null, true)).data.pendingOrders
            : (await apiRequest('/admin/shops?status=PENDING', 'GET', null, true)).data.length;
        badge.textContent = count;
        badge.hidden = count === 0;
    } catch (e) {
        // Không có con số cũng không ảnh hưởng trang
    }
}

document.addEventListener('DOMContentLoaded', () => {
    // Người bán không kiểm tra vai trò lưu trong trình duyệt: vai trò vừa được duyệt có thể chưa cập nhật,
    // server mới là nơi quyết định
    if (!isLoggedIn() || (!isSellerPanel() && !hasRole('ROLE_ADMIN'))) {
        window.location.href = '/login.html';
        return;
    }
    renderAdminLayout();
});
