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

// Tải một ảnh lên (multipart, nên không dùng apiRequest). Trả về đường dẫn ảnh
// Ảnh quá giới hạn 2 MB của máy chủ (thường là ảnh chụp bằng điện thoại) được thu nhỏ thành JPEG.
// GIF giữ nguyên để không mất chuyển động; file không đọc được thì gửi nguyên cho máy chủ báo lỗi.
async function shrinkImage(file) {
    const MAX_BYTES = 2 * 1024 * 1024;
    if (file.size <= MAX_BYTES || !/^image\/(jpeg|png|webp)$/.test(file.type)) return file;
    let bitmap;
    try {
        bitmap = await createImageBitmap(file, { imageOrientation: 'from-image' });
    } catch (e) {
        return file;
    }
    for (const [side, quality] of [[1600, 0.85], [1280, 0.8], [1000, 0.75]]) {
        const scale = Math.min(1, side / Math.max(bitmap.width, bitmap.height));
        const canvas = document.createElement('canvas');
        canvas.width = Math.round(bitmap.width * scale);
        canvas.height = Math.round(bitmap.height * scale);
        const context = canvas.getContext('2d');
        context.fillStyle = '#fff'; // JPEG không có nền trong suốt
        context.fillRect(0, 0, canvas.width, canvas.height);
        context.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
        const blob = await new Promise(resolve => canvas.toBlob(resolve, 'image/jpeg', quality));
        if (blob && blob.size <= MAX_BYTES) {
            return new File([blob], file.name.replace(/\.\w+$/, '') + '.jpg', { type: 'image/jpeg' });
        }
    }
    return file;
}

async function uploadImage(file) {
    file = await shrinkImage(file);
    const form = new FormData();
    form.append('file', file);
    const response = await fetch(`${API_BASE}/seller/uploads`, {
        method: 'POST',
        headers: { 'Authorization': `Bearer ${getToken()}` },
        body: form
    });
    const body = await response.json().catch(() => null);
    if (!response.ok) {
        throw new Error((body && body.message) || `Lỗi hệ thống (${response.status})`);
    }
    return body.data.url;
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

// Hộp thoại nằm trong trang, thay cho confirm()/prompt() của trình duyệt:
// một số trình duyệt nhúng chặn hộp thoại gốc và tự trả lời "Không" nên nút bấm không làm gì
function openDialog(message, withInput) {
    return new Promise(resolve => {
        const dialog = document.createElement('dialog');
        dialog.className = 'app-dialog';
        dialog.innerHTML = `
            <form method="dialog">
                <p></p>
                ${withInput ? '<input type="text" class="form-control" maxlength="250" required>' : ''}
                <div class="app-dialog-actions">
                    <button type="button" class="btn btn-outline btn-sm" value="cancel">Hủy</button>
                    <button type="submit" class="btn btn-primary btn-sm" value="ok">Đồng ý</button>
                </div>
            </form>`;
        dialog.querySelector('p').textContent = message;
        // Trả kết quả ngay khi bấm: sự kiện 'close' của dialog bị hoãn khi tab đang ẩn
        const finish = accepted => {
            const text = withInput ? dialog.querySelector('input').value.trim() : '';
            dialog.close();
            dialog.remove();
            resolve(withInput ? (accepted ? text : null) : accepted);
        };
        dialog.querySelector('button[value="cancel"]').onclick = () => finish(false);
        dialog.querySelector('form').onsubmit = e => { e.preventDefault(); finish(true); };
        dialog.addEventListener('cancel', e => { e.preventDefault(); finish(false); }); // phím Esc
        document.body.appendChild(dialog);
        dialog.showModal();
    });
}

// Trả về true nếu người dùng đồng ý
const askConfirm = message => openDialog(message, false);
// Trả về nội dung đã nhập, hoặc null nếu người dùng hủy
const askText = message => openDialog(message, true);

// "3.890.000 ₫ - 6.680.000 ₫" khi các phân loại có giá khác nhau
function priceText(product) {
    const min = formatPrice(product.minPrice);
    return Number(product.maxPrice) > Number(product.minPrice) ? `${min} - ${formatPrice(product.maxPrice)}` : min;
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

// Tên tiếng Việt cho các mã trạng thái (server và CSS vẫn dùng mã tiếng Anh)
const STATUS_LABELS = {
    order: { PENDING: 'Chờ xác nhận', PROCESSING: 'Đang xử lý', COMPLETED: 'Hoàn tất', CANCELLED: 'Đã hủy' },
    shopOrder: {
        PENDING: 'Chờ xác nhận', CONFIRMED: 'Đã xác nhận', PROCESSING: 'Đang chuẩn bị hàng',
        SHIPPING: 'Đang giao', DELIVERED: 'Đã giao', CANCELLED: 'Đã hủy'
    },
    shop: { PENDING: 'Chờ duyệt', ACTIVE: 'Đang hoạt động', SUSPENDED: 'Tạm khóa', REJECTED: 'Bị từ chối' },
    product: { ACTIVE: 'Đang bán', INACTIVE: 'Tạm ẩn', DRAFT: 'Bản nháp', REJECTED: 'Bị từ chối' },
    stock: { RESTOCK: 'Nhập kho', ADJUST: 'Điều chỉnh', RESERVE: 'Giữ chỗ', RELEASE: 'Hoàn kho', SALE: 'Xuất bán' },
    role: { ROLE_CUSTOMER: 'Khách hàng', ROLE_SELLER: 'Người bán', ROLE_ADMIN: 'Quản trị viên' }
};

function statusLabel(kind, code) {
    return (STATUS_LABELS[kind] && STATUS_LABELS[kind][code]) || code || '';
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

