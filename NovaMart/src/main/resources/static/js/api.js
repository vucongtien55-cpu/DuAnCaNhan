/**
 * NovaMart - API Client & Session Manager
 */

const API_BASE = '/api/v1';

// Session Storage Helpers
function getToken() {
    return localStorage.getItem('novamart_token');
}

function setToken(token) {
    if (token) localStorage.setItem('novamart_token', token);
    else localStorage.removeItem('novamart_token');
}

function getUser() {
    const userStr = localStorage.getItem('novamart_user');
    try {
        return userStr ? JSON.parse(userStr) : null;
    } catch (e) {
        return null;
    }
}

function setUser(user) {
    if (user) localStorage.setItem('novamart_user', JSON.stringify(user));
    else localStorage.removeItem('novamart_user');
}

// Đọc thời điểm hết hạn (exp, tính bằng giây) từ payload JWT. Trả về null nếu token hỏng.
function getTokenExpiry(token) {
    try {
        const payload = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
        const exp = JSON.parse(atob(payload)).exp;
        return typeof exp === 'number' ? exp : null;
    } catch (e) {
        return null;
    }
}

// Xóa phiên đăng nhập ở trình duyệt (không gọi server)
function clearSession() {
    localStorage.removeItem('novamart_token');
    localStorage.removeItem('novamart_user');
}

function isLoggedIn() {
    const token = getToken();
    if (!token) return false;

    // Token hỏng hoặc đã hết hạn thì coi như chưa đăng nhập và dọn luôn localStorage
    const exp = getTokenExpiry(token);
    if (!exp || exp * 1000 <= Date.now()) {
        clearSession();
        return false;
    }
    return true;
}

// Hỏi server token còn hiệu lực không (có thể đã bị thu hồi do đăng xuất ở thiết bị khác hoặc bị khóa)
// và cập nhật lại họ tên/role mới nhất. Trả về true nếu phiên còn hợp lệ.
async function verifySession() {
    if (!isLoggedIn()) return false;

    try {
        const response = await fetch(`${API_BASE}/users/me`, {
            headers: { 'Authorization': `Bearer ${getToken()}`, 'Accept': 'application/json' }
        });
        if (response.status === 401) {
            clearSession();
            return false;
        }
        if (response.ok) {
            const resData = await response.json();
            if (resData && resData.data) {
                const { email, fullName, roles } = resData.data;
                setUser({ ...getUser(), email, fullName, roles });
            }
        }
    } catch (e) {
        // Lỗi mạng: giữ nguyên phiên hiện tại, không đăng xuất người dùng
    }
    return isLoggedIn();
}

function hasRole(roleName) {
    const user = getUser();
    if (!user || !user.roles) return false;
    return user.roles.includes(roleName);
}

function logout() {
    // Báo server thu hồi token. Gọi fetch trực tiếp (không qua apiRequest) để tránh vòng lặp khi nhận 401;
    // keepalive giữ request chạy tiếp dù trang đã chuyển hướng.
    const token = getToken();
    if (token) {
        fetch(`${API_BASE}/auth/logout`, {
            method: 'POST',
            headers: { 'Authorization': `Bearer ${token}` },
            keepalive: true
        }).catch(() => {});
    }

    clearSession();
    window.location.href = '/login.html';
}

// API Call Wrapper
async function apiRequest(endpoint, method = 'GET', data = null, requiresAuth = false) {
    const headers = {
        'Content-Type': 'application/json',
        'Accept': 'application/json'
    };

    // Chỉ gửi token còn hạn (isLoggedIn tự dọn token đã hết hạn)
    const sentToken = isLoggedIn() ? getToken() : null;
    if (sentToken) {
        headers['Authorization'] = `Bearer ${sentToken}`;
    }

    const config = {
        method,
        headers
    };

    if (data && (method === 'POST' || method === 'PUT' || method === 'PATCH')) {
        config.body = JSON.stringify(data);
    }

    try {
        const response = await fetch(`${API_BASE}${endpoint}`, config);
        const resData = await response.json().catch(() => null);

        if (!response.ok) {
            // Đã gửi token mà vẫn bị 401: token bị thu hồi/hết hạn -> xóa phiên và về trang đăng nhập.
            // Token đã vô hiệu nên không cần gọi API logout.
            if (response.status === 401 && (sentToken || requiresAuth) && endpoint !== '/auth/login') {
                clearSession();
                window.location.href = '/login.html?expired=1';
                return null;
            }
            let errMsg = (resData && resData.message) ? resData.message : `Lỗi hệ thống (${response.status})`;
            // Lỗi validation: server trả về data = { tenTruong: thongBao }, hiển thị chi tiết cho người dùng
            if (resData && resData.data && typeof resData.data === 'object' && !Array.isArray(resData.data)) {
                const details = Object.values(resData.data).filter(v => typeof v === 'string');
                if (details.length) errMsg = details.join('. ');
            }
            throw new Error(errMsg);
        }

        return resData;
    } catch (error) {
        console.error(`API Error [${method} ${endpoint}]:`, error);
        throw error;
    }
}

// Toast Notifications
function showToast(message, type = 'info') {
    let container = document.getElementById('toastContainer');
    if (!container) {
        container = document.createElement('div');
        container.id = 'toastContainer';
        container.className = 'toast-container';
        document.body.appendChild(container);
    }

    const toast = document.createElement('div');
    toast.className = `toast ${type === 'error' ? 'toast-error' : (type === 'success' ? 'toast-success' : '')}`;
    // Dùng textContent để message (có thể đến từ server) không bị thực thi như HTML
    const span = document.createElement('span');
    span.textContent = message;
    toast.appendChild(span);

    container.appendChild(toast);

    setTimeout(() => {
        toast.style.opacity = '0';
        toast.style.transform = 'translateY(10px)';
        toast.style.transition = 'all 0.3s ease';
        setTimeout(() => toast.remove(), 300);
    }, 3500);
}

// Escape ký tự đặc biệt trước khi chèn dữ liệu người dùng vào innerHTML (chống XSS)
function escapeHtml(value) {
    if (value === undefined || value === null) return '';
    return String(value)
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;')
        .replace(/'/g, '&#39;');
}

// URL ảnh do người bán nhập: chỉ nhận http(s) hoặc đường dẫn nội bộ, và escape trước khi đặt vào thuộc tính
const DEFAULT_IMAGE = 'https://images.unsplash.com/photo-1544816155-12df9643f363?auto=format&fit=crop&w=600&q=80';

function safeImageUrl(url, fallback = DEFAULT_IMAGE) {
    return /^(https?:\/\/|\/(?!\/))/i.test(url || '') ? escapeHtml(url) : fallback;
}

// Format Currency
function formatPrice(amount) {
    if (amount === undefined || amount === null) return '0 ₫';
    return new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND' }).format(amount);
}

function formatDate(dateStr) {
    if (!dateStr) return '';
    const date = new Date(dateStr);
    return date.toLocaleDateString('vi-VN', {
        year: 'numeric',
        month: '2-digit',
        day: '2-digit',
        hour: '2-digit',
        minute: '2-digit'
    });
}

