package com.example.vinguyen.controller;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Exposes OpenAPI 3.0 specification (/v3/api-docs) and interactive Swagger UI (/swagger-ui.html)
 * as required by the UniTrade project handover deliverables (Table 4.2).
 */
@RestController
public class SwaggerController {

    @GetMapping(value = "/v3/api-docs", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> openApiSpec() {
        Map<String, Object> spec = new LinkedHashMap<>();
        spec.put("openapi", "3.0.3");
        spec.put("info", Map.of(
                "title", "UniTrade API — Website trao đổi và mua bán đồ cũ sinh viên",
                "version", "3.0.0",
                "description", "Tài liệu đặc tả API chuẩn OpenAPI 3.0 cho hệ thống UniTrade (PTDA14 — Nhóm 14, ĐH Công nghiệp Hà Nội). Bao gồm đầy đủ 4 Use Case (US01–US12): Xác thực .edu.vn + JWT, Đăng tin + Cloudinary/Fallback, Tìm kiếm Full-text & Bộ lọc đa tiêu chí, Liên hệ Zalo + Rate Limiting 10/phút, Báo cáo vi phạm, Cổng Admin RBAC 403 & Dashboard thống kê +07:00."
        ));
        spec.put("servers", List.of(Map.of("url", "/", "description", "Current Server")));
        spec.put("components", Map.of(
                "securitySchemes", Map.of(
                        "bearerAuth", Map.of(
                                "type", "http",
                                "scheme", "bearer",
                                "bearerFormat", "JWT"
                        )
                )
        ));

        Map<String, Object> paths = new LinkedHashMap<>();
        paths.put("/api/auth/register", Map.of("post", op("UC01 - Authentication", "Đăng ký tài khoản email sinh viên (.edu.vn) (US01)", false)));
        paths.put("/api/auth/login", Map.of("post", op("UC01 - Authentication", "Đăng nhập bảo mật bcrypt & cấp phát JWT (US02)", false)));
        paths.put("/api/auth/me", Map.of("get", op("UC01 - Authentication", "Lấy thông tin tài khoản hiện tại", true)));
        paths.put("/api/profile", Map.of(
                "get", op("UC01 - Profile", "Xem hồ sơ cá nhân (US04)", true),
                "put", op("UC01 - Profile", "Cập nhật họ tên, SĐT, trường ĐH, ảnh đại diện (US04)", true)
        ));
        paths.put("/api/profile/notifications", Map.of("get", op("UC01 - Profile", "Danh sách thông báo (kể cả lý do khóa bài từ Admin)", true)));
        paths.put("/api/universities", Map.of("get", op("Reference", "Danh sách chuẩn hóa 12 Trường Đại học Hà Nội", false)));
        paths.put("/api/categories", Map.of("get", op("Reference", "Danh sách 8 danh mục đồ cũ sinh viên", false)));
        paths.put("/api/uploads/images", Map.of("post", op("UC02 - Listings & Upload", "Upload nhiều ảnh lên Cloudinary hoặc lưu trữ dự phòng cục bộ (US03)", true)));
        paths.put("/api/products", Map.of("post", op("UC02 - Listings & Upload", "Đăng tin thanh lý / trao đổi đồ cũ (US03)", true)));
        paths.put("/api/products/search", Map.of("get", op("UC03 - Search & Filter", "Tìm kiếm toàn văn tiếng Việt có/không dấu & Bộ lọc đa tiêu chí <200ms (US05, US06)", false)));
        paths.put("/api/products/suggestions", Map.of("get", op("UC03 - Search & Filter", "Gợi ý từ khóa tức thì (Instant Suggestion) (US05)", false)));
        paths.put("/api/products/{id}", Map.of(
                "get", op("UC03 - Search & Filter", "Xem chi tiết sản phẩm kèm slider đa ảnh & tin liên quan (US07)", false),
                "put", op("UC04 - Manage Listings", "Chỉnh sửa tin đăng cá nhân (US09)", true)
        ));
        paths.put("/api/products/{id}/contact", Map.of("post", op("UC03 - Seller Contact", "Xem SĐT & link Zalo người bán kèm Rate Limiting 10 lần/phút (US08)", true)));
        paths.put("/api/products/my", Map.of("get", op("UC04 - Manage Listings", "Danh sách tin đăng cá nhân theo trạng thái (US09)", true)));
        paths.put("/api/products/{id}/status", Map.of("patch", op("UC04 - Manage Listings", "Chuyển trạng thái Đang bán / Đã bán (SOLD) / Đã ẩn (US09)", true)));
        paths.put("/api/reports", Map.of("post", op("UC04 - Reports", "Gửi báo cáo vi phạm (chống trùng lặp 1 người/1 tin) (US10)", true)));
        paths.put("/api/admin/reports", Map.of("get", op("UC04 - Admin RBAC (403)", "Danh sách báo cáo vi phạm & cảnh báo ngưỡng >=3 báo cáo (US11)", true)));
        paths.put("/api/admin/reports/{id}/lock-product", Map.of("post", op("UC04 - Admin RBAC (403)", "Khóa bài đăng vi phạm & thông báo người bán trong 1 DB Transaction (US11)", true)));
        paths.put("/api/admin/reports/{id}/dismiss", Map.of("post", op("UC04 - Admin RBAC (403)", "Bỏ qua báo cáo không đủ căn cứ (US11)", true)));
        paths.put("/api/admin/users", Map.of("get", op("UC04 - Admin RBAC (403)", "Danh sách tài khoản sinh viên (US11)", true)));
        paths.put("/api/admin/users/{id}/lock", Map.of("post", op("UC04 - Admin RBAC (403)", "Khóa tài khoản vi phạm & chặn JWT ngay lập tức (US11)", true)));
        paths.put("/api/admin/stats", Map.of("get", op("UC04 - Admin Dashboard", "Số liệu thống kê biểu đồ Chart.js theo múi giờ +07:00 (US12)", true)));
        spec.put("paths", paths);

        return ResponseEntity.ok(spec);
    }

    @GetMapping(value = "/swagger-ui.html", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> swaggerUiHtml() {
        String html = """
                <!DOCTYPE html>
                <html lang="vi">
                <head>
                  <meta charset="UTF-8">
                  <meta name="viewport" content="width=device-width, initial-scale=1.0">
                  <title>UniTrade Swagger OpenAPI 3.0</title>
                  <link rel="stylesheet" href="https://unpkg.com/swagger-ui-dist@5.17.14/swagger-ui.css" />
                  <style>
                    body { margin: 0; font-family: system-ui, -apple-system, sans-serif; background: #f8fafc; }
                    .top-bar-custom { background: #0f172a; color: #fff; padding: 12px 24px; display: flex; justify-content: space-between; align-items: center; }
                    .top-bar-custom a { color: #38bdf8; text-decoration: none; font-weight: 600; }
                  </style>
                </head>
                <body>
                  <div class="top-bar-custom">
                    <div><strong>UniTrade API Docs</strong> — OpenAPI 3.0 (PTDA14 — Nhóm 14)</div>
                    <a href="/">← Quay lại Website UniTrade</a>
                  </div>
                  <div id="swagger-ui"></div>
                  <script src="https://unpkg.com/swagger-ui-dist@5.17.14/swagger-ui-bundle.js"></script>
                  <script>
                    window.onload = function() {
                      SwaggerUIBundle({ url: '/v3/api-docs', dom_id: '#swagger-ui', deepLinking: true });
                    };
                  </script>
                </body>
                </html>
                """;
        return ResponseEntity.ok(html);
    }

    private Map<String, Object> op(String tag, String summary, boolean auth) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("tags", List.of(tag));
        m.put("summary", summary);
        if (auth) {
            m.put("security", List.of(Map.of("bearerAuth", List.of())));
        }
        m.put("responses", Map.of("200", Map.of("description", "Thành công")));
        return m;
    }
}
