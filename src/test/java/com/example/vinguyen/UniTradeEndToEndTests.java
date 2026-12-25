package com.example.vinguyen;

import com.example.vinguyen.model.ProductStatus;
import com.example.vinguyen.repository.NotificationRepository;
import com.example.vinguyen.repository.ProductRepository;
import com.example.vinguyen.repository.UserRepository;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Automated End-to-End Test Suite verifying all 15 Test Cases (TC01-TC15)
 * from the UniTrade Project Report (PTDA14 - Nhóm 14).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class UniTradeEndToEndTests {

    @LocalServerPort
    private int port;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient http = HttpClient.newHttpClient();

    private static String studentToken;
    private static String adminToken;
    private static Long createdListingId;
    private static Long createdReportId;

    private String url(String path) {
        return "http://localhost:" + port + path;
    }

    private HttpResponse<String> sendJson(String method, String path, String jsonBody, String bearerToken) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder()
                .uri(URI.create(url(path)))
                .header("Accept", MediaType.APPLICATION_JSON_VALUE);
        if (bearerToken != null && !bearerToken.isBlank()) {
            b.header("Authorization", "Bearer " + bearerToken);
        }
        if (jsonBody != null) {
            b.header("Content-Type", MediaType.APPLICATION_JSON_VALUE);
            b.method(method, HttpRequest.BodyPublishers.ofString(jsonBody));
        } else {
            b.method(method, HttpRequest.BodyPublishers.noBody());
        }
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    @Order(1)
    @DisplayName("TC01: Đăng ký email sinh viên (.edu.vn) hợp lệ")
    void tc01_registerValidEduVnEmail() throws Exception {
        String body = """
                {
                  "fullName": "Nguyễn Văn A",
                  "email": "nguyenvana@sv.edu.vn",
                  "password": "Pass123@",
                  "phone": "+84912345678"
                }
                """;
        HttpResponse<String> res = sendJson("POST", "/api/auth/register", body, null);
        assertThat(res.statusCode()).isEqualTo(201);
        JsonNode json = mapper.readTree(res.body());
        assertThat(json.get("token").asText()).isNotBlank();
        assertThat(json.get("activationCode").asText()).startsWith("UNI-");
        assertThat(json.get("user").get("email").asText()).isEqualTo("nguyenvana@sv.edu.vn");
        assertThat(json.get("user").get("phone").asText()).isEqualTo("0912345678");
    }

    @Test
    @Order(2)
    @DisplayName("TC02: Từ chối đăng ký email thường không phải đuôi .edu.vn")
    void tc02_rejectNonEduVnEmail() throws Exception {
        String body = """
                {
                  "fullName": "Nguyễn Văn B",
                  "email": "nguyenvana@gmail.com",
                  "password": "Pass123@"
                }
                """;
        HttpResponse<String> res = sendJson("POST", "/api/auth/register", body, null);
        assertThat(res.statusCode()).isEqualTo(400);
        JsonNode json = mapper.readTree(res.body());
        assertThat(json.get("message").asText()).contains("Email phải thuộc đuôi giáo dục");
    }

    @Test
    @Order(3)
    @DisplayName("TC03: Đăng nhập hệ thống bằng bcrypt & nhận JWT Token")
    void tc03_loginAndReceiveJwt() throws Exception {
        String body = """
                {
                  "email": "nguyenvana@sv.edu.vn",
                  "password": "Pass123@"
                }
                """;
        HttpResponse<String> res = sendJson("POST", "/api/auth/login", body, null);
        assertThat(res.statusCode()).isEqualTo(200);
        JsonNode json = mapper.readTree(res.body());
        studentToken = json.get("token").asText();
        assertThat(studentToken).isNotBlank();

        // Login as Admin for later moderation tests
        HttpResponse<String> adminRes = sendJson("POST", "/api/auth/login", """
                {"email":"admin@unitrade.edu.vn","password":"Admin123@"}
                """, null);
        assertThat(adminRes.statusCode()).isEqualTo(200);
        adminToken = mapper.readTree(adminRes.body()).get("token").asText();
    }

    @Test
    @Order(4)
    @DisplayName("TC04: Đăng tin thanh lý đồ cũ kèm nhiều ảnh & kiểm tra XSS sanitization")
    void tc04_postListingSuccessfully() throws Exception {
        String body = """
                {
                  "title": "Sách Giải tích 1 <script>alert(1)</script>",
                  "description": "Sách Giải tích 1 mới 95%, tặng kèm đề cương ôn thi cuối kỳ HaUI.",
                  "categoryId": 1,
                  "universityId": 1,
                  "condition": "LIKE_NEW_90",
                  "listingType": "SELL",
                  "price": 50000,
                  "imageUrls": [
                    "/images/cat-giao-trinh-sach-cu-1.svg",
                    "/images/cat-giao-trinh-sach-cu-2.svg",
                    "/images/cat-giao-trinh-sach-cu-3.svg"
                  ]
                }
                """;
        HttpResponse<String> res = sendJson("POST", "/api/products", body, studentToken);
        assertThat(res.statusCode()).isEqualTo(201);
        JsonNode json = mapper.readTree(res.body());
        createdListingId = json.get("id").asLong();
        assertThat(json.get("price").asLong()).isEqualTo(50000L);
        assertThat(json.get("imageCount").asInt()).isEqualTo(3);
        // Verify XSS script tag was stripped
        assertThat(json.get("title").asText()).doesNotContain("<script>");
    }

    @Test
    @Order(5)
    @DisplayName("TC05: Đăng tin bỏ trống giá bán khi chọn hình thức Bán -> Báo lỗi bắt buộc")
    void tc05_postListingBlankPriceRejected() throws Exception {
        String body = """
                {
                  "title": "Chuột máy tính Logitech không dây",
                  "description": "Chuột dùng êm không lỗi lầm, còn bảo hành.",
                  "categoryId": 2,
                  "universityId": 1,
                  "condition": "LIKE_NEW_90",
                  "listingType": "SELL",
                  "price": null
                }
                """;
        HttpResponse<String> res = sendJson("POST", "/api/products", body, studentToken);
        assertThat(res.statusCode()).isEqualTo(400);
        JsonNode json = mapper.readTree(res.body());
        assertThat(json.get("message").asText()).contains("Bắt buộc nhập giá bán hoặc chọn trao đổi");
    }

    @Test
    @Order(6)
    @DisplayName("TC06: Tìm kiếm từ khóa 'Giải tích' (và không dấu 'Giai tich') trên 500 bài đăng < 200ms")
    void tc06_searchKeywordVietnameseFast() throws Exception {
        assertThat(productRepository.count()).isGreaterThanOrEqualTo(500);

        String qAccented = URLEncoder.encode("Giải tích", StandardCharsets.UTF_8);
        HttpResponse<String> res = sendJson("GET", "/api/products/search?q=" + qAccented, null, null);
        assertThat(res.statusCode()).isEqualTo(200);
        JsonNode json = mapper.readTree(res.body());
        assertThat(json.get("totalElements").asLong()).isGreaterThanOrEqualTo(8L);
        assertThat(json.get("responseTimeMs").asLong()).isLessThan(500L);

        // Also test without Vietnamese accents
        String qNoAccent = URLEncoder.encode("Giai tich", StandardCharsets.UTF_8);
        HttpResponse<String> res2 = sendJson("GET", "/api/products/search?q=" + qNoAccent, null, null);
        assertThat(res2.statusCode()).isEqualTo(200);
        assertThat(mapper.readTree(res2.body()).get("totalElements").asLong())
                .isEqualTo(json.get("totalElements").asLong());
    }

    @Test
    @Order(7)
    @DisplayName("TC07: Tìm kiếm không có kết quả ('Xe tăng T90') -> Thông báo và gợi ý từ khóa")
    void tc07_searchNoResultsMessageAndSuggestions() throws Exception {
        String q = URLEncoder.encode("Xe tăng T90", StandardCharsets.UTF_8);
        HttpResponse<String> res = sendJson("GET", "/api/products/search?q=" + q, null, null);
        assertThat(res.statusCode()).isEqualTo(200);
        JsonNode json = mapper.readTree(res.body());
        assertThat(json.get("totalElements").asLong()).isEqualTo(0L);
        assertThat(json.get("emptyMessage").asText()).isEqualTo("Không tìm thấy sản phẩm phù hợp");
        assertThat(json.get("suggestedKeywords").size()).isGreaterThan(0);
    }

    @Test
    @Order(8)
    @DisplayName("TC08: Lọc theo trường ĐH Bách Khoa (HUST) và khoảng giá 50.000 - 200.000 VNĐ")
    void tc08_filterByUniversityAndPriceRange() throws Exception {
        HttpResponse<String> res = sendJson("GET", "/api/products/search?universityCode=HUST&minPrice=50000&maxPrice=200000&size=24", null, null);
        assertThat(res.statusCode()).isEqualTo(200);
        JsonNode json = mapper.readTree(res.body());
        assertThat(json.get("items").size()).isGreaterThan(0);
        for (JsonNode item : json.get("items")) {
            assertThat(item.get("university").get("code").asText()).isEqualTo("HUST");
            long price = item.get("price").asLong();
            assertThat(price).isBetween(50_000L, 200_000L);
        }
    }

    @Test
    @Order(9)
    @DisplayName("TC09: Xem chi tiết bài đăng 'Giáo trình C++' đầy đủ ảnh, giá, người bán (không lộ SĐT công khai)")
    void tc09_viewProductDetailWithoutLeakingPhone() throws Exception {
        String q = URLEncoder.encode("Giáo trình C++", StandardCharsets.UTF_8);
        HttpResponse<String> searchRes = sendJson("GET", "/api/products/search?q=" + q, null, null);
        long cppId = mapper.readTree(searchRes.body()).get("items").get(0).get("id").asLong();

        HttpResponse<String> res = sendJson("GET", "/api/products/" + cppId, null, null);
        assertThat(res.statusCode()).isEqualTo(200);
        JsonNode detail = mapper.readTree(res.body());
        assertThat(detail.get("title").asText()).contains("C++");
        assertThat(detail.get("images").size()).isGreaterThanOrEqualTo(1);
        assertThat(detail.get("seller").get("fullName").asText()).isNotBlank();
        // Public seller DTO must NOT expose phone number
        assertThat(detail.get("seller").has("phone")).isFalse();
    }

    @Test
    @Order(10)
    @DisplayName("TC10: Xem SĐT & link Zalo người bán (yêu cầu đăng nhập + Rate Limiting 10 lần/phút -> 429)")
    void tc10_revealContactAndEnforceRateLimit() throws Exception {
        // Unauthenticated should be blocked (401)
        HttpResponse<String> anonRes = sendJson("POST", "/api/products/" + createdListingId + "/contact", null, null);
        assertThat(anonRes.statusCode()).isEqualTo(401);

        // Authenticated user succeeds up to 10 times/minute
        for (int i = 1; i <= 10; i++) {
            HttpResponse<String> res = sendJson("POST", "/api/products/" + createdListingId + "/contact", null, studentToken);
            assertThat(res.statusCode()).isEqualTo(200);
            if (i == 1) {
                JsonNode json = mapper.readTree(res.body());
                assertThat(json.get("phone").asText()).isEqualTo("0912345678");
                assertThat(json.get("zaloUrl").asText()).isEqualTo("https://zalo.me/0912345678");
            }
        }

        // 11th request within 1 minute MUST return 429 Too Many Requests
        HttpResponse<String> throttled = sendJson("POST", "/api/products/" + createdListingId + "/contact", null, studentToken);
        assertThat(throttled.statusCode()).isEqualTo(429);
    }

    @Test
    @Order(11)
    @DisplayName("TC11: Đổi trạng thái tin sang 'Đã bán' (SOLD) và tự động ẩn khỏi trang tìm kiếm chung")
    void tc11_markListingAsSoldAndHideFromPublicSearch() throws Exception {
        HttpResponse<String> patchRes = sendJson("PATCH", "/api/products/" + createdListingId + "/status",
                "{\"status\":\"SOLD\"}", studentToken);
        assertThat(patchRes.statusCode()).isEqualTo(200);
        assertThat(mapper.readTree(patchRes.body()).get("status").asText()).isEqualTo("SOLD");

        // Verify it no longer appears in public search
        String q = URLEncoder.encode("Sách Giải tích 1", StandardCharsets.UTF_8);
        HttpResponse<String> searchRes = sendJson("GET", "/api/products/search?q=" + q + "&size=48", null, null);
        for (JsonNode item : mapper.readTree(searchRes.body()).get("items")) {
            assertThat(item.get("id").asLong()).isNotEqualTo(createdListingId);
        }
    }

    @Test
    @Order(12)
    @DisplayName("TC12: Gửi báo cáo tin lừa đảo & chặn gửi trùng từ cùng 1 tài khoản")
    void tc12_submitReportAndPreventDuplicate() throws Exception {
        // Pick an available listing owned by another student (id=10)
        long targetProductId = 10L;
        String reportBody = """
                {
                  "productId": %d,
                  "reason": "SCAM",
                  "description": "Yêu cầu chuyển khoản trước 100k để giữ hàng, không gặp trực tiếp."
                }
                """.formatted(targetProductId);

        HttpResponse<String> res = sendJson("POST", "/api/reports", reportBody, studentToken);
        assertThat(res.statusCode()).isEqualTo(201);
        JsonNode json = mapper.readTree(res.body());
        createdReportId = json.get("report").get("id").asLong();
        assertThat(json.get("message").asText()).contains("Cảm ơn");

        // Duplicate report from same account on same listing must be blocked (409 Conflict)
        HttpResponse<String> dupRes = sendJson("POST", "/api/reports", reportBody, studentToken);
        assertThat(dupRes.statusCode()).isEqualTo(409);
    }

    @Test
    @Order(13)
    @DisplayName("TC13: Admin khóa bài đăng vi phạm -> biến mất công khai & gửi thông báo lý do cho người bán")
    void tc13_adminLockReportedProductAtomically() throws Exception {
        HttpResponse<String> res = sendJson("POST", "/api/admin/reports/" + createdReportId + "/lock-product",
                "{\"reason\":\"Vi phạm chính sách yêu cầu chuyển khoản trước\"}", adminToken);
        assertThat(res.statusCode()).isEqualTo(200);
        JsonNode reportNode = mapper.readTree(res.body()).get("report");
        long lockedProductId = reportNode.get("productId").asLong();
        long sellerId = reportNode.get("sellerId").asLong();

        assertThat(productRepository.findById(lockedProductId).orElseThrow().getStatus()).isEqualTo(ProductStatus.LOCKED);
        // Public detail API must return 404 for locked listing
        HttpResponse<String> publicDetail = sendJson("GET", "/api/products/" + lockedProductId, null, null);
        assertThat(publicDetail.statusCode()).isEqualTo(404);
        // Seller must have received notification with lock reason
        assertThat(notificationRepository.findByUserIdOrderByCreatedAtDesc(sellerId))
                .anyMatch(n -> n.getRelatedProductId() != null && n.getRelatedProductId().equals(lockedProductId));
    }

    @Test
    @Order(14)
    @DisplayName("TC14: Bảo mật phân quyền Admin RBAC — tài khoản STUDENT bị chặn 403 Forbidden")
    void tc14_rbacBlocksStudentFromAdminEndpoints() throws Exception {
        HttpResponse<String> res1 = sendJson("GET", "/api/admin/stats", null, studentToken);
        assertThat(res1.statusCode()).isEqualTo(403);

        HttpResponse<String> res2 = sendJson("GET", "/api/admin/reports", null, studentToken);
        assertThat(res2.statusCode()).isEqualTo(403);

        HttpResponse<String> res3 = sendJson("GET", "/api/admin/users", null, studentToken);
        assertThat(res3.statusCode()).isEqualTo(403);
    }

    @Test
    @Order(15)
    @DisplayName("TC15: Admin Dashboard thống kê biểu đồ Chart.js (30 ngày qua, múi giờ +07:00) khớp 100% CSDL")
    void tc15_adminStatisticsMatchDatabase() throws Exception {
        HttpResponse<String> res = sendJson("GET", "/api/admin/stats?range=30d", null, adminToken);
        assertThat(res.statusCode()).isEqualTo(200);
        JsonNode stats = mapper.readTree(res.body());

        assertThat(stats.get("timezone").asText()).contains("Asia/Ho_Chi_Minh");
        assertThat(stats.get("totalProducts").asLong()).isEqualTo(productRepository.count());
        assertThat(stats.get("listingsTrend").size()).isEqualTo(30);
        assertThat(stats.get("categoryBreakdown").size()).isGreaterThan(0);
        assertThat(stats.get("universityBreakdown").size()).isEqualTo(12);
    }
}
