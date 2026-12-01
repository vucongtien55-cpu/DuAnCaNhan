/**
 * NovaMart - phần dùng chung cho các trang bảng quản trị: kiểm tra quyền, tải trang, phân trang.
 */
function createAdminTable({ columns, buildPath, renderRow, emptyText }) {
    const tbody = document.getElementById('adminTbody');
    const pager = document.getElementById('adminPager');
    let current = 0;
    let rows = [];

    const message = (text, color) => {
        tbody.innerHTML = `<tr><td colspan="${columns}" style="text-align: center; padding: 40px; color: ${color};">${escapeHtml(text)}</td></tr>`;
    };

    async function load(page = current) {
        if (!isLoggedIn() || !hasRole('ROLE_ADMIN')) {
            window.location.href = '/login.html';
            return;
        }
        try {
            const data = (await apiRequest(buildPath(page), 'GET', null, true)).data;
            current = data.number;
            rows = data.content;
            if (rows.length === 0) {
                message(emptyText, 'var(--text-muted)');
            } else {
                tbody.innerHTML = rows.map(renderRow).join('');
            }
            renderPager(data.totalPages);
        } catch (e) {
            message(e.message, 'var(--danger)');
        }
    }

    function renderPager(totalPages) {
        pager.innerHTML = '';
        if (totalPages <= 1) return;
        [['‹ Trước', current - 1, current === 0], ['Sau ›', current + 1, current >= totalPages - 1]]
            .forEach(([label, target, disabled]) => {
                const button = document.createElement('button');
                button.className = 'btn btn-outline btn-sm';
                button.textContent = label;
                button.disabled = disabled;
                button.onclick = () => load(target);
                pager.appendChild(button);
            });
    }

    // Chạy một thao tác rồi tải lại trang hiện tại
    async function act(path, method, successText) {
        try {
            await apiRequest(path, method, null, true);
            showToast(successText, 'success');
        } catch (e) {
            showToast(e.message, 'error');
        }
        load();
    }

    return { load, act, find: id => rows.find(row => (row.id ?? row.orderId) === id) };
}
