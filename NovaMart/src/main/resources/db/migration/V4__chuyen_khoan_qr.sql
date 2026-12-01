-- Tài khoản nhận tiền của gian hàng, dùng để tạo mã VietQR cho đơn chuyển khoản
ALTER TABLE gian_hang ADD COLUMN ma_ngan_hang varchar(6);
ALTER TABLE gian_hang ADD COLUMN so_tai_khoan varchar(19);
ALTER TABLE gian_hang ADD COLUMN ten_chu_tai_khoan varchar(50);

-- Thời điểm người bán xác nhận đã nhận được tiền của đơn con
ALTER TABLE don_hang_gian_hang ADD COLUMN ngay_nhan_tien timestamp(6);
