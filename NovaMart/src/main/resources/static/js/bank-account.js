/**
 * Khung "Tài khoản nhận chuyển khoản" trên trang Kênh người bán. Cần api.js nạp trước.
 */
const BANK_STATUS = {
    UNVERIFIED: ['Chưa xác minh', 'warning'],
    PENDING: ['Chờ Admin duyệt', 'warning'],
    VERIFIED: ['Đã xác minh', 'success'],
    REJECTED: ['Bị từ chối', 'danger']
};

let bankAccount = null;
let bankAccountType = 'QRIBFTTA';

const byBankId = id => document.getElementById(id);

async function loadBankAccount() {
    const banks = (await apiRequest('/seller/banks', 'GET', null, true)).data;
    const select = byBankId('bankCode');
    select.length = 1;
    banks.forEach(bank => select.add(new Option(bank.name, bank.bin)));
    renderBankAccount((await apiRequest('/seller/bank-account', 'GET', null, true)).data);
}

function renderBankAccount(account) {
    bankAccount = account;
    const [label, color] = BANK_STATUS[account.status] || ['Chưa khai báo', 'dark'];
    byBankId('bankStatus').innerHTML = `<span class="badge badge-${color}">${label}</span>`
        + (account.note ? ` <span style="color: var(--danger);">${escapeHtml(account.note)}</span>` : '');
    byBankId('bankCurrent').innerHTML = account.accountNumber
        ? `<span data-no-i18n>${escapeHtml(account.bankName)} · ${escapeHtml(account.accountNumber)} · ${escapeHtml(account.accountName)}</span>`
        : 'Chưa có tài khoản nên khách chỉ thanh toán được khi nhận hàng.';

    byBankId('bankCode').value = account.bankCode || '';
    byBankId('bankAccountNumber').value = account.accountNumber || '';
    byBankId('bankAccountName').value = account.accountName || '';
    bankAccountType = account.accountType || 'QRIBFTTA';
    byBankId('bankPassword').value = '';
    byBankId('bankRemoveBtn').hidden = !account.accountNumber;

    const box = byBankId('bankVerify');
    box.hidden = !account.status || account.status === 'VERIFIED';
    if (box.hidden) return;
    if (account.status === 'PENDING') {
        box.innerHTML = '<p>Yêu cầu đã gửi. Admin đang đối chiếu giao dịch xác minh của bạn.</p>';
        return;
    }
    const platform = account.platform;
    box.innerHTML = !platform
        ? '<p>Sàn chưa cấu hình tài khoản nhận xác minh, vui lòng liên hệ quản trị viên.</p>'
        : `
            <p><strong>Xác minh tài khoản:</strong> <span>chuyển một khoản nhỏ từ chính tài khoản trên tới tài khoản của sàn, ghi đúng nội dung.</span></p>
            <div class="verify-grid">
                <img src="${platform.qrImage}" alt="Mã QR xác minh">
                <dl>
                    <dt>Ngân hàng</dt><dd data-no-i18n>${escapeHtml(platform.bankName)}</dd>
                    <dt>Số tài khoản</dt><dd data-no-i18n>${escapeHtml(platform.accountNumber)}</dd>
                    <dt>Chủ tài khoản</dt><dd data-no-i18n>${escapeHtml(platform.accountName)}</dd>
                    <dt>Nội dung</dt><dd data-no-i18n>${escapeHtml(account.verificationCode)}</dd>
                </dl>
            </div>
            <button type="button" class="btn btn-primary btn-sm" onclick="submitBankVerification()">Tôi đã chuyển khoản, gửi duyệt</button>`;
}

async function handleBankQr(input) {
    if (!input.files.length) return;
    try {
        const form = new FormData();
        form.append('file', await shrinkImage(input.files[0]));
        const response = await fetch(`${API_BASE}/seller/bank-account/qr`,
            { method: 'POST', headers: { 'Authorization': `Bearer ${getToken()}` }, body: form });
        const body = await response.json().catch(() => null);
        if (!response.ok) throw new Error((body && body.message) || `Lỗi hệ thống (${response.status})`);
        byBankId('bankCode').value = body.data.bankCode;
        byBankId('bankAccountNumber').value = body.data.accountNumber;
        bankAccountType = body.data.accountType;
        showToast('Đã đọc mã QR. Kiểm tra lại, nhập tên chủ tài khoản và mật khẩu rồi lưu.', 'success');
        byBankId('bankAccountName').focus();
    } catch (e) {
        showToast(e.message, 'error');
    }
    input.value = '';
}

async function bankRequest(path, method, data, successText) {
    try {
        renderBankAccount((await apiRequest(path, method, data, true)).data);
        showToast(successText, 'success');
    } catch (e) {
        showToast(e.message, 'error');
    }
}

function saveBankAccount(event) {
    event.preventDefault();
    bankRequest('/seller/bank-account', 'PUT', {
        bankCode: byBankId('bankCode').value,
        accountNumber: byBankId('bankAccountNumber').value.replace(/\s/g, ''),
        // Ngân hàng yêu cầu tên không dấu: tự bỏ dấu nếu người bán gõ có dấu
        accountName: byBankId('bankAccountName').value.trim()
            .normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/đ/g, 'd').replace(/Đ/g, 'D'),
        accountType: bankAccountType,
        password: byBankId('bankPassword').value
    }, 'Đã lưu tài khoản nhận tiền');
}

async function removeBankAccount() {
    const password = byBankId('bankPassword').value;
    if (!password) {
        showToast('Nhập mật khẩu vào ô bên trên rồi bấm xóa.', 'error');
        return;
    }
    if (!await askConfirm('Xóa tài khoản nhận tiền? Khách sẽ không chuyển khoản được cho gian hàng.')) return;
    bankRequest('/seller/bank-account/remove', 'POST', { password }, 'Đã xóa tài khoản nhận tiền');
}

function submitBankVerification() {
    bankRequest('/seller/bank-account/submit', 'POST', null, 'Đã gửi yêu cầu xác minh');
}
