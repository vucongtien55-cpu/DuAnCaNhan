# NovaMart

Sàn thương mại điện tử nhiều gian hàng. Java 21, Spring Boot 3.4, PostgreSQL, HTML/CSS/JavaScript.

## Chạy trên máy

1. Tạo database `novamart` trong PostgreSQL.
2. Sao chép `.env.example` thành `.env` và điền `DB_PASSWORD`, `JWT_SECRET` (tối thiểu 32 ký tự), `ADMIN_PASSWORD`.
3. Chạy `./gradlew bootRun`, mở http://localhost:8082

## Database

Schema do Flyway quản lý trong `src/main/resources/db/migration`.

- Muốn đổi cấu trúc: thêm file mới `V3__mo_ta.sql`. Không sửa file đã phát hành.
- Database trống được tạo từ `V1`. Database đã có bảng được đánh dấu ở `V1` rồi chạy các file tiếp theo.
- Database đã có bảng nhưng thiếu cột so với code hiện tại sẽ không khởi động (Hibernate `validate`).
- Sao lưu trước khi nâng cấp: `pg_dump -U postgres -f backups/novamart.sql novamart`

## Test

```
./gradlew test
```

Mặc định chỉ chạy unit test. Test tích hợp cần một database riêng có chữ `test` trong tên:

```
TEST_DB_URL=jdbc:postgresql://localhost:5432/novamart_test TEST_DB_PASSWORD=... ./gradlew test
```

## Docker

```
docker compose up --build
```

## Thanh toán chuyển khoản (VietQR)

Thêm vào `.env`:

```
PLATFORM_BANK_BIN=          # BIN ngân hàng của sàn, ví dụ MB là 970422
PLATFORM_BANK_ACCOUNT=      # tài khoản sàn nhận khoản chuyển xác minh
PLATFORM_BANK_NAME=         # tên chủ tài khoản, không dấu
PAYMENT_MANUAL_CONFIRM=false # true CHỈ khi thử nghiệm
```

1. Người bán khai báo tài khoản (tải ảnh QR ngân hàng hoặc nhập tay), phải nhập mật khẩu.
2. Người bán chuyển một khoản nhỏ **từ chính tài khoản đó** tới tài khoản sàn với đúng mã, rồi gửi duyệt.
3. Admin đối chiếu sao kê ở **Admin → Tài khoản ngân hàng** rồi duyệt hoặc từ chối.
4. Chỉ tài khoản đã duyệt mới nhận chuyển khoản. Mỗi đơn con chụp lại tài khoản, số tiền, nội dung lúc đặt hàng
   và sinh mã VietQR riêng ngay trên máy chủ (không gửi dữ liệu ra ngoài).

Chưa có webhook ngân hàng: đơn chuyển khoản chỉ được ghi nhận đã trả khi `PAYMENT_MANUAL_CONFIRM=true`
(người bán tự bấm, được ghi rõ là xác nhận thủ công). CRC hợp lệ của mã QR không chứng minh quyền sở hữu tài khoản.

Thử đọc ảnh QR thật: đặt ảnh PNG/JPEG vào `testdata-local/qr/` (không đưa lên git) rồi chạy
`./gradlew test --tests "*VietQrRealImageTest"`.

`src/main/resources/banks.json` là bản chụp danh sách ngân hàng từ `https://api.vietqr.io/v2/banks`.

## Trước khi đưa lên máy chủ thật

- `PASSWORD_RESET_SHOW_CODE=false`, `PASSWORD_RESET_LOG_CODE=false` và `PAYMENT_MANUAL_CONFIRM=false`
- Cấu hình SMTP (`spring.mail.*`) nếu cần gửi mã qua email.
- Cần webhook giao dịch ngân hàng trước khi nhận tiền thật tự động; hoàn tiền được thực hiện bên ngoài rồi ghi nhận trong trang quản trị.
- Sao lưu cả database và thư mục `uploads`.
