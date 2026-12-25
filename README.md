# UniTrade — Website Trao đổi và Mua bán Đồ cũ dành cho Sinh viên

> **Dự án PTDA14 — Nhóm 14 (Lớp 2026IT607100, Khoa CNTT, Trường CNTT&TT — Đại học Công nghiệp Hà Nội)**  
> **Giảng viên hướng dẫn:** ThS. Nguyễn Đức Lưu  
> **Thành viên:** Nguyễn Văn Vĩ (PO), Nghiêm Duy Khang (SM), Vi Trung Nguyên, Trần Huy Nam, Bùi Tiến Mạnh

---

## 1. Phạm vi tính năng đã triển khai (4 Use Case / 12 User Stories / 60 Story Points)

### Sprint 1 — Nền tảng, Xác thực & Đăng tin (UC01, UC02)
- **US01:** Đăng ký tài khoản xác thực email sinh viên đuôi giáo dục `.edu.vn` (hỗ trợ tên miền nhiều cấp như `sv.edu.vn`, `st.haui.edu.vn`, `sis.hust.edu.vn`), kiểm tra trùng lặp, mã hóa mật khẩu bằng **bcrypt**.
- **US02:** Đăng nhập bảo mật bằng **bcrypt & JWT Token**, tự động kiểm tra lại trạng thái `ACTIVE` trong CSDL trên mỗi request để chặn ngay tài khoản bị khóa.
- **US03:** Đăng tin thanh lý (có giá) hoặc trao đổi đồ cũ, kéo thả nhiều ảnh kèm **nén ảnh trình duyệt `<1MB`**, tích hợp **Cloudinary API** cùng lưu trữ dự phòng cục bộ (`/uploads`).
- **US04:** Xem và cập nhật hồ sơ cá nhân (ảnh đại diện, SĐT chuẩn hóa 10 số, trường Đại học) và hộp thư thông báo.

### Sprint 2 — Tìm kiếm, Lọc đa tiêu chí & Liên hệ (UC03)
- **US05:** Tìm kiếm toàn văn (Full-text Search) hỗ trợ tiếng Việt **có dấu và không dấu**, gợi ý từ khóa tức thì (*Instant Suggestion*), phản hồi nhanh `<200ms` trên 500 bài đăng mẫu, thông báo và gợi ý từ khóa khi không có kết quả.
- **US06:** Bộ lọc đa tiêu chí (Dynamic Query Builder) theo 12 trường Đại học Hà Nội, danh mục, khoảng giá, tình trạng, hình thức bán/trao đổi và sắp xếp; giao diện **Sidebar trên Desktop** và **Bottom Drawer trượt mượt trên Mobile**.
- **US07:** Trang chi tiết sản phẩm với **Image Slider đa ảnh** (lazy load, phóng to lightbox), thông tin người bán và danh sách tin liên quan.
- **US08:** Liên hệ người bán an toàn — không lộ SĐT ở danh sách công khai, yêu cầu đăng nhập để mở modal xem SĐT & mở trực tiếp **Zalo (`https://zalo.me/...`)**, áp dụng **Rate Limiting tối đa 10 lần/phút/tài khoản** (trả về HTTP `429`).

### Sprint 3 — Quản lý tin, Báo cáo & Cổng Quản trị Admin (UC04)
- **US09:** Quản lý tin đăng cá nhân với bộ lọc Đang bán / Đã bán / Đã ẩn / Bị khóa; chuyển trạng thái **`Đã bán` (`SOLD`)** hiển thị nhãn xám và tự động ẩn khỏi tìm kiếm chung ngay lập tức.
- **US10:** Gửi báo cáo vi phạm (Lừa đảo, Hàng giả, Sai giá/danh mục...) kèm ràng buộc **chống gửi trùng lặp** 1 tài khoản / 1 bài đăng.
- **US11:** Cổng quản trị Admin bảo vệ chặt bằng **RBAC Middleware** (tài khoản `STUDENT` truy cập `/api/admin/**` hoặc `/admin/dashboard` bị chặn `403 Forbidden`), cảnh báo tin chạm ngưỡng **`>=3` báo cáo**, thao tác khóa tin + gửi thông báo lý do tới người bán trong cùng **1 DB Transaction**, và khóa tài khoản vi phạm.
- **US12:** Dashboard thống kê **Chart.js** trực quan theo múi giờ **`Asia/Ho_Chi_Minh (+07:00)`** (7 ngày qua, 30 ngày qua, theo tuần, cơ cấu danh mục và phân bố theo 12 trường ĐH).

---

## 2. Hướng dẫn chạy nhanh (Local — Không cần cài MySQL)

Mặc định dự án dùng H2 nhúng chế độ tương thích MySQL và tự động khởi tạo sẵn **12 trường ĐH Hà Nội, 8 danh mục, tài khoản demo, 500 bài đăng đồ cũ và báo cáo mẫu**:

```powershell
# PowerShell (Windows)
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot'
.\gradlew.bat bootRun
```

Mở trình duyệt:
- **Website UniTrade:** http://localhost:8080
- **Swagger OpenAPI 3.0:** http://localhost:8080/swagger-ui.html

### Tài khoản Demo có sẵn
| Vai trò | Email | Mật khẩu |
|---|---|---|
| **Quản trị viên (Admin)** | `admin@unitrade.edu.vn` | `Admin123@` |
| **Sinh viên mẫu (HaUI)** | `sinhvien@haui.edu.vn` | `Pass123@` |
| **Sinh viên mẫu (HUST)** | `buitienmanh@hust.edu.vn` | `Pass123@` |

---

## 3. Chạy Production với Docker Compose & MySQL 8.0

```bash
docker compose up --build -d
```

Lệnh trên sẽ khởi tạo MySQL 8.0 với collation `utf8mb4_unicode_ci`, áp dụng schema `docker/schema.sql` (kèm `FULLTEXT INDEX` và Compound Index `(university_id, category_id, price)`), và khởi chạy ứng dụng UniTrade tại cổng `8080`.

---

## 4. Chạy bộ kiểm thử tự động 15 kịch bản (TC01–TC15)

```powershell
.\gradlew.bat test
```
