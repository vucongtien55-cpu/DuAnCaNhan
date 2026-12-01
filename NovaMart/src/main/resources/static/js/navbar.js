/**
 * NovaMart - Global Navbar & Footer Component
 */

function renderNavbar() {
    const headerContainer = document.getElementById('siteHeader');
    if (!headerContainer) return;

    const user = getUser();
    const isLogged = isLoggedIn();
    const isAdmin = hasRole('ROLE_ADMIN');
    const isSeller = hasRole('ROLE_SELLER');

    let userMenuHtml = '';
    if (isLogged && user) {
        userMenuHtml = `
            <div class="user-dropdown" id="userDropdown">
                <button class="user-profile-btn" onclick="toggleDropdown(event)">
                    <div class="user-avatar-circle">${escapeHtml((user.fullName || user.email || '').charAt(0).toUpperCase())}</div>
                    <span>${escapeHtml(user.fullName || user.email)}</span>
                    <span style="font-size: 10px;">▼</span>
                </button>
                <div class="dropdown-menu" id="dropdownMenu">
                    <a href="/profile.html" class="dropdown-item">👤 <span data-i18n="profile">Hồ sơ cá nhân</span></a>
                    <a href="/orders.html" class="dropdown-item">📦 <span data-i18n="my_orders">Đơn hàng của tôi</span></a>
                    <a href="/wishlist.html" class="dropdown-item">❤️ <span>Yêu thích</span></a>
                    <div class="dropdown-divider"></div>
                    ${isSeller ? `<a href="/seller-dashboard.html" class="dropdown-item">🏪 <span data-i18n="seller_portal">Kênh Người Bán</span></a>` : `<a href="/seller-apply.html" class="dropdown-item">✨ <span data-i18n="seller_register">Đăng ký bán hàng</span></a>`}
                    ${isAdmin ? `<a href="/admin-dashboard.html" class="dropdown-item">🛡️ <span data-i18n="admin_portal">Admin Portal</span></a>` : ''}
                    <div class="dropdown-divider"></div>
                    <a href="javascript:void(0)" onclick="logout()" class="dropdown-item" style="color: var(--danger);">🚪 <span data-i18n="logout">Đăng xuất</span></a>
                </div>
            </div>
        `;
    } else {
        userMenuHtml = `
            <a href="/login.html" class="btn btn-outline btn-sm" data-i18n="login">Đăng nhập</a>
            <a href="/register.html" class="btn btn-primary btn-sm" data-i18n="register">Đăng ký</a>
        `;
    }

    let portalBadges = '';
    if (isAdmin) {
        portalBadges += `<a href="/admin-dashboard.html" class="admin-portal-badge">🛡️ ADMIN PORTAL</a>`;
    }
    if (isSeller) {
        portalBadges += `<a href="/seller-dashboard.html" class="seller-portal-btn" data-i18n="seller_portal">Kênh Người Bán</a>`;
    } else if (isLogged) {
        portalBadges += `<a href="/seller-apply.html" class="nav-link" style="font-weight: 600;" data-i18n="seller_register">Đăng ký bán hàng</a>`;
    }

    // Thanh tìm kiếm trên đầu trang chỉ có ở giao diện Guest (<body class="guest">)
    const searchHtml = document.body.classList.contains('guest') ? `
        <form class="header-search" action="/products.html" role="search">
            <input type="search" name="search" placeholder="Tìm sản phẩm..." aria-label="Tìm sản phẩm">
            <button type="submit">Tìm kiếm</button>
        </form>` : '';

    headerContainer.innerHTML = `
        <div class="container">
            <div class="navbar-inner">
                <a href="/index.html" class="logo-brand">
                    <span>NovaMart</span>
                    <span class="logo-dot">▪</span>
                </a>
                ${searchHtml}

                <ul class="nav-menu" id="navMenu">
                    <li><a href="/index.html" class="nav-link" data-i18n="home">Trang chủ</a></li>
                    <li><a href="/products.html" class="nav-link" data-i18n="products">Sản phẩm</a></li>
                    <li class="nav-lang-item" data-no-i18n>
                        <button class="btn-lang" onclick="toggleLanguage()">🌐 ${currentLang === 'vi' ? 'English' : 'Tiếng Việt'}</button>
                    </li>
                </ul>

                <div class="nav-actions">
                    <button class="btn-lang" onclick="toggleLanguage()" title="Change Language">
                        🌐 <span id="langBtnText">${currentLang === 'vi' ? 'Tiếng Việt' : 'English'}</span>
                    </button>

                    ${portalBadges}

                    ${isLogged ? `<a href="/notifications.html" class="cart-icon-btn" title="Thông báo">
                        🔔
                        <span class="cart-count-badge" id="noticeBadge" style="display: none;">0</span>
                    </a>` : ''}

                    <a href="/cart.html" class="cart-icon-btn" title="Giỏ hàng">
                        🛒
                        <span class="cart-count-badge" id="cartCountBadge" style="display: none;">0</span>
                    </a>

                    ${userMenuHtml}

                    <button class="nav-toggle" onclick="toggleNavMenu()" aria-label="Mở menu"
                            aria-controls="navMenu" aria-expanded="false" id="navToggle">☰</button>
                </div>
            </div>
        </div>
    `;

    applyTranslations();
    updateCartCount();
    updateNoticeCount();
    renderCategoryLinks();
}

async function updateNoticeCount() {
    const badge = document.getElementById('noticeBadge');
    if (!badge || !isLoggedIn()) return;
    try {
        const { unread } = (await apiRequest('/notifications')).data;
        badge.innerText = unread;
        badge.style.display = unread > 0 ? 'flex' : 'none';
    } catch (e) {
        // Không có số thông báo cũng không ảnh hưởng trang
    }
}

function toggleNavMenu() {
    const open = document.getElementById('navMenu').classList.toggle('open');
    document.getElementById('navToggle').setAttribute('aria-expanded', String(open));
}

// Menu và chân trang lấy danh mục thật từ server (tối đa 3 danh mục gốc), chỉ gọi một lần
let categoryRequest = null;

async function renderCategoryLinks() {
    categoryRequest = categoryRequest || apiRequest('/categories').then(res => res.data).catch(() => []);
    const categories = (await categoryRequest).filter(c => !c.parentId).slice(0, 3);

    const fill = (listId, itemClass, linkClass) => {
        const list = document.getElementById(listId);
        if (!list) return;
        list.querySelectorAll('[data-category]').forEach(item => item.remove());
        categories.forEach(c => {
            const item = document.createElement('li');
            item.className = itemClass;
            item.setAttribute('data-no-i18n', ''); // tên danh mục là dữ liệu, giữ nguyên
            item.dataset.category = c.id;
            const link = document.createElement('a');
            link.className = linkClass;
            link.href = `/products.html?categoryId=${c.id}`;
            link.textContent = c.name;
            item.appendChild(link);
            list.appendChild(item);
        });
    };
    fill('navMenu', '', 'nav-link');
    fill('footerCategories', 'footer-link-item', '');
}

function toggleDropdown(e) {
    e.stopPropagation();
    const dropdown = document.getElementById('userDropdown');
    if (dropdown) dropdown.classList.toggle('active');
}

document.addEventListener('click', () => {
    const dropdown = document.getElementById('userDropdown');
    if (dropdown) dropdown.classList.remove('active');
});

function toggleLanguage() {
    const nextLang = currentLang === 'vi' ? 'en' : 'vi';
    setLanguage(nextLang);
}

async function updateCartCount() {
    const badge = document.getElementById('cartCountBadge');
    if (!badge || !isLoggedIn()) return;

    try {
        const res = await apiRequest('/cart');
        if (res && res.data && res.data.shopGroups) {
            let total = 0;
            res.data.shopGroups.forEach(group => {
                if (group.items) total += group.items.reduce((sum, item) => sum + item.quantity, 0);
            });
            badge.innerText = total;
            badge.style.display = total > 0 ? 'flex' : 'none';
        }
    } catch (e) {
        // Silently fail if guest or cart empty
    }
}

function renderFooter() {
    const footerContainer = document.getElementById('siteFooter');
    if (!footerContainer) return;

    footerContainer.innerHTML = `
        <div class="container">
            <div class="footer-grid">
                <div>
                    <div class="footer-logo">NovaMart ▪</div>
                    <p class="footer-desc">Tuyển chọn nghệ nhân & thương hiệu thủ công tinh hoa Việt Nam. Mỗi món đồ là một câu chuyện chế tác giàu bản sắc.</p>
                </div>
                <div>
                    <h4 class="footer-heading">Khám phá</h4>
                    <ul class="footer-links" id="footerCategories">
                        <li class="footer-link-item"><a href="/products.html">Tất cả sản phẩm</a></li>
                    </ul>
                </div>
                <div>
                    <h4 class="footer-heading">Dành cho đối tác</h4>
                    <ul class="footer-links">
                        <li class="footer-link-item"><a href="/seller-apply.html">Mở gian hàng kinh doanh</a></li>
                        <li class="footer-link-item"><a href="/seller-dashboard.html">Kênh Người Bán</a></li>
                        <li class="footer-link-item"><a href="/admin-dashboard.html">Admin Portal</a></li>
                    </ul>
                </div>
                <div>
                    <h4 class="footer-heading">Hỗ trợ khách hàng</h4>
                    <ul class="footer-links">
                        <li class="footer-link-item"><a href="/support.html#giao-nhan">Chính sách giao nhận & COD</a></li>
                        <li class="footer-link-item"><a href="/support.html#doi-tra">Bảo hành & Đổi trả 7 ngày</a></li>
                        <li class="footer-link-item"><a href="tel:19008888">Hotline: 1900 8888</a></li>
                    </ul>
                </div>
            </div>
            <div class="footer-bottom">
                <div>© 2026 NovaMart. Tất cả quyền được bảo lưu.</div>
                <div>Sàn Thương Mại Điện Tử Nghệ Nhân & Xưởng Chế Tác</div>
            </div>
        </div>
    `;
    applyTranslations();
    renderCategoryLinks();
}

document.addEventListener('DOMContentLoaded', async () => {
    renderNavbar();
    renderFooter();

    // Kiểm tra phiên với server rồi vẽ lại navbar nếu trạng thái đăng nhập/role/họ tên thay đổi
    if (getToken()) {
        const before = localStorage.getItem('novamart_user');
        await verifySession();
        if (localStorage.getItem('novamart_user') !== before) {
            renderNavbar();
        }
    }
});

