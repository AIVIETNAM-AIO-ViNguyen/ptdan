package com.example.vinguyen.service;

import com.example.vinguyen.model.*;
import com.example.vinguyen.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Seeds standardized reference data and 500 realistic student secondhand listings
 * across 12 Hanoi universities (as specified in UniTrade Report Sprint 2 & Sprint 3).
 */
@Component
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final UniversityRepository universityRepository;
    private final CategoryRepository categoryRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final ReportRepository reportRepository;
    private final PasswordEncoder passwordEncoder;
    private final boolean seedEnabled;
    private final int targetProductCount;

    public DataSeeder(
            UniversityRepository universityRepository,
            CategoryRepository categoryRepository,
            UserRepository userRepository,
            ProductRepository productRepository,
            ReportRepository reportRepository,
            PasswordEncoder passwordEncoder,
            @Value("${unitrade.seed.enabled:true}") boolean seedEnabled,
            @Value("${unitrade.seed.product-count:500}") int targetProductCount) {
        this.universityRepository = universityRepository;
        this.categoryRepository = categoryRepository;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.reportRepository = reportRepository;
        this.passwordEncoder = passwordEncoder;
        this.seedEnabled = seedEnabled;
        this.targetProductCount = targetProductCount;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (!seedEnabled) return;

        List<University> universities = seedUniversities();
        List<Category> categories = seedCategories();

        if (userRepository.count() == 0) {
            List<User> users = seedUsers(universities);
            if (productRepository.count() == 0 && targetProductCount > 0) {
                List<Product> products = seedProducts(users, universities, categories, targetProductCount);
                seedReports(users, products);
                log.info("UniTrade DataSeeder complete: {} universities, {} categories, {} users, {} products.",
                        universities.size(), categories.size(), users.size(), products.size());
            }
        } else {
            refreshSeededProductPhotosAndDiversity();
        }
    }

    /**
     * Upgrades existing seeded listings in local DB so every item uses its exact matching
     * single-item local photo and Page 1 showcases 12 completely distinct items with zero repeated photos.
     */
    private void refreshSeededProductPhotosAndDiversity() {
        List<Product> all = productRepository.findAll();
        if (all.isEmpty()) return;

        // 1. Upgrade repetitive smaller categories in existing DB so every category has 5-6 diverse items & unique photos
        diversifyExistingSmallCategories(all);

        // 2. Ensure EVERY seeded product matches its exact 1-to-1 unique image by product name
        List<Product> updatedProducts = new ArrayList<>();
        for (Product p : all) {
            boolean isSeededImg = p.getImages().isEmpty() || p.getImages().stream()
                    .allMatch(img -> img.getImageUrl() != null && img.getImageUrl().startsWith("/images/"));
            if (!isSeededImg) continue;

            List<String> expectedPhotos = resolveLocalPhotos(p.getCategory().getSlug(), p.getTitle(), p.getId().intValue());
            List<String> currentPhotos = p.getImages().stream().map(ProductImage::getImageUrl).toList();
            if (!expectedPhotos.equals(currentPhotos)) {
                p.getImages().clear();
                for (int i = 0; i < expectedPhotos.size(); i++) {
                    p.addImage(new ProductImage(expectedPhotos.get(i), i, i == 0));
                }
                updatedProducts.add(p);
            }
        }
        if (!updatedProducts.isEmpty()) {
            productRepository.saveAll(updatedProducts);
        }

        // 3. Ensure within EVERY category, the newest 5-6 AVAILABLE items have distinct thumbnails,
        // AND overall top 24 AVAILABLE items have 24 unique thumbnails!
        Instant now = Instant.now();
        Map<String, List<Product>> byCategory = new LinkedHashMap<>();
        for (Product p : all) {
            if (p.getStatus() != ProductStatus.AVAILABLE || p.getImages().isEmpty()) continue;
            if (p.getTitle().contains("Yêu cầu cọc") || p.getTitle().contains("chuyển khoản trước")) continue;
            byCategory.computeIfAbsent(p.getCategory().getSlug(), k -> new ArrayList<>()).add(p);
        }

        Set<Long> topIds = new HashSet<>();
        int catOffset = 0;
        for (List<Product> catList : byCategory.values()) {
            Set<String> seenInCat = new HashSet<>();
            int rankInCat = 0;
            for (Product p : catList) {
                String thumb = p.getImages().get(0).getImageUrl();
                if (seenInCat.add(thumb)) {
                    productRepository.updateCreatedAt(p.getId(), now.minus(6L + rankInCat * 2L, ChronoUnit.HOURS).minus(catOffset * 5L, ChronoUnit.MINUTES));
                    topIds.add(p.getId());
                    rankInCat++;
                    if (rankInCat == 6) break;
                }
            }
            catOffset++;
        }

        Set<String> seenGlobal = new HashSet<>();
        List<Product> uniqueTop = new ArrayList<>();
        for (Product p : all) {
            if (p.getStatus() != ProductStatus.AVAILABLE || p.getImages().isEmpty()) continue;
            if (p.getTitle().contains("Yêu cầu cọc") || p.getTitle().contains("chuyển khoản trước")) continue;
            String thumb = p.getImages().get(0).getImageUrl();
            if (seenGlobal.add(thumb)) {
                uniqueTop.add(p);
                if (uniqueTop.size() == 24) break;
            }
        }
        for (int i = 0; i < uniqueTop.size(); i++) {
            Product p = uniqueTop.get(i);
            topIds.add(p.getId());
            productRepository.updateCreatedAt(p.getId(), now.minus((long) (i + 1) * 8L, ChronoUnit.MINUTES));
        }

        Instant cutoff = now.minus(36, ChronoUnit.HOURS);
        for (Product p : all) {
            if (!topIds.contains(p.getId()) && p.getCreatedAt().isAfter(cutoff)) {
                productRepository.updateCreatedAt(p.getId(), p.getCreatedAt().minus(4, ChronoUnit.DAYS));
            }
        }
        log.info("Synced 1-to-1 unique photos across all 8 categories ({} updated, {} top global unique).", updatedProducts.size(), uniqueTop.size());
    }

    private void diversifyExistingSmallCategories(List<Product> all) {
        Map<String, List<ItemTemplate>> extraByCat = Map.of(
                "the-thao-giai-tri", List.of(
                        new ItemTemplate("Đàn Guitar Acoustic gỗ thông cho người mới tập", "the-thao-giai-tri", 650_000, 1_100_000,
                                "Action thấp bấm không đau tay, âm vang ấm, tặng kèm bao da 3 lớp, capo và phím gảy.", false),
                        new ItemTemplate("Vợt cầu lông Yonex Astrox nhẹ tay đã căng lưới 10.5kg", "the-thao-giai-tri", 420_000, 750_000,
                                "Ít đánh nên pass lại cho bạn nào học thể chất cầu lông ở trường, tặng thêm 2 cuốn cán mới.", false),
                        new ItemTemplate("Bóng rổ Spalding chính hãng size 7 độ nảy chuẩn", "the-thao-giai-tri", 240_000, 380_000,
                                "Bóng da PU bám tay chơi tốt cả sân xi măng ngoài trời lẫn sân trong nhà, tặng kèm kim bơm.", false),
                        new ItemTemplate("Thảm tập Yoga TPE 2 lớp dày 6mm chống trượt kèm túi", "the-thao-giai-tri", 130_000, 220_000,
                                "Thảm còn rất mới, không mùi cao su, có dây buộc gọn dễ mang theo tới phòng tập hoặc ký túc xá.", false),
                        new ItemTemplate("Bóng đá Động Lực size 5 sân cỏ nhân tạo bền đẹp", "the-thao-giai-tri", 180_000, 290_000,
                                "Khâu chắc chắn, giữ hơi tốt, phù hợp đá giải sinh viên và giao lưu cuối tuần.", false),
                        new ItemTemplate("Bộ vợt bóng bàn 729 chính hãng kèm 3 quả bóng & bao da", "the-thao-giai-tri", 210_000, 340_000,
                                "Mặt vợt còn độ xoáy tốt, cán cầm chắc tay, học xong môn thể chất bóng bàn nên thanh lý.", false)
                ),
                "do-trao-doi-khac", List.of(
                        new ItemTemplate("Trao đổi combo Giáo trình Java + Cơ sở dữ liệu lấy sách Python", "do-trao-doi-khac", 0, 0,
                                "Mình có sẵn 2 cuốn Java và CSDL rất mới, muốn trao đổi ngang với bạn nào có sách Machine Learning hoặc Python.", true),
                        new ItemTemplate("Trao đổi giá đỡ laptop nhôm lấy đèn bàn học chống cận", "do-trao-doi-khac", 0, 0,
                                "Dư 1 giá đỡ laptop nhôm gấp gọn còn mới 95%, ưu tiên trao đổi với sinh viên khu vực Cầu Giấy - Bắc Từ Liêm.", true),
                        new ItemTemplate("Trao đổi bình giữ nhiệt Lock&Lock 500ml mới chưa dùng", "do-trao-doi-khac", 0, 0,
                                "Được tặng sinh nhật nhưng đã có bình khác, muốn đổi lấy giáo trình kinh tế hoặc đồ dùng phòng trọ.", true),
                        new ItemTemplate("Trao đổi đồng hồ báo thức LED để bàn hiển thị nhiệt độ", "do-trao-doi-khac", 0, 0,
                                "Đồng hồ màn hình gương sang trọng, chạy pin hoặc cắm cáp USB, muốn đổi lấy chuột máy tính hoặc bàn phím.", true),
                        new ItemTemplate("Trao đổi kệ gỗ nâng màn hình có ngăn kéo để đồ gọn gàng", "do-trao-doi-khac", 0, 0,
                                "Kệ gỗ chắc chắn giúp ngồi học đúng tư thế không mỏi cổ, muốn đổi lấy sách TOEIC hoặc balo sinh viên.", true),
                        new ItemTemplate("Trao đổi hộp cơm giữ nhiệt 2 tầng inox 304 kèm túi giữ ấm", "do-trao-doi-khac", 0, 0,
                                "Hộp sạch đẹp giữ nóng 5 tiếng phù hợp mang cơm trưa lên giảng đường, nhận đổi đồ dùng học tập.", true)
                ),
                "thoi-trang-sinh-vien", List.of(
                        new ItemTemplate("Balo laptop 15.6 inch chống sốc chống thấm nước", "thoi-trang-sinh-vien", 120_000, 240_000,
                                "Ngăn đựng laptop đệm dày, nhiều ngăn phụ đựng sạc chuột và giáo trình, khóa kéo mượt.", true),
                        new ItemTemplate("Áo khoác gió sinh viên nhẹ thoáng size L mặc 2 lần", "thoi-trang-sinh-vien", 90_000, 170_000,
                                "Form rộng thoải mái, cản gió tốt mùa thu đông Hà Nội, không xù lông.", true),
                        new ItemTemplate("Balo vải Canvas màu be tối giản đi học siêu nhẹ", "thoi-trang-sinh-vien", 110_000, 190_000,
                                "Đựng vừa laptop 14 inch và 4 cuốn giáo trình, vải dày dặn giặt máy thoải mái.", true),
                        new ItemTemplate("Giày Sneaker trắng cổ thấp sinh viên size 41 mới 95%", "thoi-trang-sinh-vien", 220_000, 360_000,
                                "Đi rất êm chân, dễ phối đồ đi học hàng ngày, đế chưa mòn, đã vệ sinh sạch sẽ.", false),
                        new ItemTemplate("Túi Tote vải canvas dày có khóa kéo đựng sách vở", "thoi-trang-sinh-vien", 65_000, 120_000,
                                "Có ngăn nhỏ bên trong đựng thẻ sinh viên và chìa khóa, form đứng không bị nhão.", true),
                        new ItemTemplate("Áo Hoodie nỉ bông form rộng unisex màu xanh navy", "thoi-trang-sinh-vien", 140_000, 230_000,
                                "Chất nỉ ấm áp không bai xù, mũ 2 lớp đứng form, phù hợp mặc mùa đông đi học.", false)
                ),
                "xe-dap-phuong-tien", List.of(
                        new ItemTemplate("Xe đạp thể thao Galaxy A5 khung nhôm 21 tốc độ", "xe-dap-phuong-tien", 1_650_000, 2_450_000,
                                "Xe đi học hàng ngày từ KTX ra giảng đường, phanh đĩa ăn, lốp còn mới, tặng kèm khóa dây và chuông.", false),
                        new ItemTemplate("Xe đạp mini Thống Nhất màu pastel bền bỉ", "xe-dap-phuong-tien", 750_000, 1_150_000,
                                "Có giỏ đựng balo rộng rãi và yên sau chắc chắn. Đã tra dầu xích chạy cực nhẹ.", false),
                        new ItemTemplate("Mũ bảo hiểm 3/4 Royal có kính chắn gió mới 95%", "xe-dap-phuong-tien", 180_000, 280_000,
                                "Đội rất ít, lớp lót bên trong sạch thơm, kính trong không trầy xước.", false),
                        new ItemTemplate("Khóa chữ U chống cắt lõi thép bọc silicon cho xe đạp", "xe-dap-phuong-tien", 95_000, 165_000,
                                "Kèm đủ 2 chìa khóa chống sao chép và giá gắn khung xe cực kỳ an toàn khi gửi xe ở trường.", false),
                        new ItemTemplate("Bơm xe đạp cầm tay hợp kim nhôm gọn nhẹ có đồng hồ", "xe-dap-phuong-tien", 85_000, 145_000,
                                "Bơm được cả van xe đạp thể thao lẫn van xe máy, để vừa trong cốp hoặc balo.", true)
                ),
                "dung-cu-hoc-tap", List.of(
                        new ItemTemplate("Máy tính cầm tay Casio fx-580VN X chính hãng còn tem", "dung-cu-hoc-tap", 380_000, 490_000,
                                "Hàng chính hãng Bitex còn nguyên tem chống giả, phím bấm nảy, pin khỏe, dùng được trong mọi kỳ thi đại học.", false),
                        new ItemTemplate("Bộ Kit học Arduino UNO R3 + cảm biến đầy đủ", "dung-cu-hoc-tap", 220_000, 360_000,
                                "Làm xong đồ án môn Hệ thống nhúng nên pass lại hộp linh kiện: bo mạch UNO, breadboard, LED, dây cắm, cảm biến siêu âm.", true),
                        new ItemTemplate("Bảng vẽ đồ họa Wacom Intuos S cho sinh viên thiết kế", "dung-cu-hoc-tap", 750_000, 1_100_000,
                                "Đủ bút cảm ứng và 3 ngòi dự phòng, kết nối USB ổn định với Windows và macOS.", false),
                        new ItemTemplate("Bộ thước kỹ thuật & compa inox chuyên dụng vẽ cơ khí", "dung-cu-hoc-tap", 65_000, 125_000,
                                "Đủ thước thẳng 30cm, ê-ke, thước đo độ, compa kim loại hộp nhựa nguyên vẹn cho sinh viên kỹ thuật.", true),
                        new ItemTemplate("Combo sổ tay bìa cứng A5 & bộ 6 bút highlight pastel", "dung-cu-hoc-tap", 55_000, 105_000,
                                "Giấy dày 100gsm không lem mực, bút nhớ dòng màu dịu mắt phục vụ ôn thi cuối kỳ.", true)
                )
        );

        List<Product> toSave = new ArrayList<>();
        for (Map.Entry<String, List<ItemTemplate>> entry : extraByCat.entrySet()) {
            String slug = entry.getKey();
            List<ItemTemplate> tpls = entry.getValue();
            List<Product> catItems = all.stream()
                    .filter(p -> p.getCategory().getSlug().equals(slug))
                    .toList();
            for (int i = 0; i < catItems.size(); i++) {
                Product p = catItems.get(i);
                ItemTemplate tpl = tpls.get(i % tpls.size());
                String newTitle = tpl.title() + " - Khu vực " + p.getUniversity().getCode();
                if (!p.getTitle().startsWith(tpl.title())) {
                    p.setTitle(newTitle);
                    p.setDescription(tpl.desc() + " Liên hệ xem đồ trực tiếp quanh khu vực " + p.getUniversity().getAddress() + ".");
                    if (tpl.maxPrice() == 0) {
                        p.setListingType(ListingType.EXCHANGE);
                        p.setPrice(0L);
                    } else if (p.getListingType() == ListingType.SELL) {
                        long mid = ((tpl.minPrice() + tpl.maxPrice()) / 2 / 5000) * 5000;
                        p.setPrice(mid + (long) (i % 5) * 10_000L);
                    }
                    p.setSearchText(TextNormalizer.buildProductSearchText(
                            p.getTitle(), p.getDescription(), p.getCategory().getName(),
                            p.getUniversity().getCode(), p.getUniversity().getName()));
                    toSave.add(p);
                }
            }
        }
        if (!toSave.isEmpty()) {
            productRepository.saveAll(toSave);
        }
    }

    private List<University> seedUniversities() {
        if (universityRepository.count() > 0) {
            return universityRepository.findAllByOrderByNameAsc();
        }
        List<University> list = List.of(
                new University("HAUI", "Đại học Công nghiệp Hà Nội", "ĐH Công nghiệp HN (HaUI)", "haui.edu.vn", "298 Cầu Diễn, Bắc Từ Liêm, Hà Nội"),
                new University("HUST", "Đại học Bách khoa Hà Nội", "ĐH Bách khoa HN (HUST)", "hust.edu.vn", "1 Đại Cồ Việt, Hai Bà Trưng, Hà Nội"),
                new University("VNU", "Đại học Quốc gia Hà Nội", "ĐH Quốc gia HN (VNU)", "vnu.edu.vn", "144 Xuân Thủy, Cầu Giấy, Hà Nội"),
                new University("NEU", "Đại học Kinh tế Quốc dân", "ĐH Kinh tế Quốc dân (NEU)", "neu.edu.vn", "207 Giải Phóng, Hai Bà Trưng, Hà Nội"),
                new University("PTIT", "Học viện Công nghệ Bưu chính Viễn thông", "HV Bưu chính Viễn thông (PTIT)", "ptit.edu.vn", "Km10 Nguyễn Trãi, Hà Đông, Hà Nội"),
                new University("FTU", "Đại học Ngoại thương", "ĐH Ngoại thương (FTU)", "ftu.edu.vn", "91 Chùa Láng, Đống Đa, Hà Nội"),
                new University("HUCE", "Đại học Xây dựng Hà Nội", "ĐH Xây dựng HN (HUCE)", "huce.edu.vn", "55 Giải Phóng, Hai Bà Trưng, Hà Nội"),
                new University("UTC", "Đại học Giao thông Vận tải", "ĐH Giao thông Vận tải (UTC)", "utc.edu.vn", "3 Cầu Giấy, Đống Đa, Hà Nội"),
                new University("HANU", "Đại học Hà Nội", "ĐH Hà Nội (HANU)", "hanu.edu.vn", "Km9 Nguyễn Trãi, Nam Từ Liêm, Hà Nội"),
                new University("TLU", "Đại học Thủy lợi", "ĐH Thủy lợi (TLU)", "tlu.edu.vn", "175 Tây Sơn, Đống Đa, Hà Nội"),
                new University("TMU", "Đại học Thương mại", "ĐH Thương mại (TMU)", "tmu.edu.vn", "79 Hồ Tùng Mậu, Cầu Giấy, Hà Nội"),
                new University("AJC", "Học viện Báo chí và Tuyên truyền", "HV Báo chí & Tuyên truyền (AJC)", "ajc.edu.vn", "36 Xuân Thủy, Cầu Giấy, Hà Nội")
        );
        return universityRepository.saveAll(list);
    }

    private List<Category> seedCategories() {
        if (categoryRepository.count() > 0) {
            return categoryRepository.findAllByOrderByIdAsc();
        }
        List<Category> list = List.of(
                new Category("giao-trinh-sach-cu", "Giáo trình & Sách cũ", "book", "Giáo trình đại học, đề cương ôn thi, sách chuyên ngành, tài liệu học tập"),
                new Category("thiet-bi-dien-tu", "Thiết bị điện tử", "laptop", "Laptop, bàn phím cơ, chuột, tai nghe, máy tính cầm tay Casio, màn hình"),
                new Category("do-gia-dung-phong-tro", "Đồ gia dụng phòng trọ", "home", "Quạt điện, nồi cơm điện, ấm siêu tốc, bàn học gấp gọn, kệ sách, đèn bàn"),
                new Category("xe-dap-phuong-tien", "Xe đạp & Phương tiện", "bike", "Xe đạp thể thao, xe đạp sinh viên, mũ bảo hiểm, khóa xe"),
                new Category("dung-cu-hoc-tap", "Dụng cụ học tập", "pen", "Máy tính Casio fx-580VN X, bảng vẽ kỹ thuật, bộ thực hành điện tử Arduino"),
                new Category("thoi-trang-sinh-vien", "Thời trang & Balo", "bag", "Balo laptop, áo khoác đồng phục, giày thể thao, túi tote sinh viên"),
                new Category("the-thao-giai-tri", "Thể thao & Giải trí", "ball", "Vợt cầu lông, đàn guitar acoustic, bóng rổ, thảm tập gym"),
                new Category("do-trao-doi-khac", "Đồ trao đổi & Khác", "swap", "Các vật dụng sinh hoạt khác cần trao đổi hoặc thanh lý nhanh")
        );
        return categoryRepository.saveAll(list);
    }

    private List<User> seedUsers(List<University> universities) {
        Map<String, University> uniByCode = new HashMap<>();
        for (University u : universities) {
            uniByCode.put(u.getCode(), u);
        }

        String adminPass = passwordEncoder.encode("Admin123@");
        String studentPass = passwordEncoder.encode("Pass123@");

        List<User> users = new ArrayList<>();

        // Admin account (PTDA14 Product Owner / System Admin)
        users.add(createUser("admin@unitrade.edu.vn", adminPass, "Nguyễn Văn Vĩ (Admin)", "0386142026",
                uniByCode.get("HAUI"), Role.ADMIN));

        // Demo Student accounts (matching report team & test cases)
        users.add(createUser("sinhvien@haui.edu.vn", studentPass, "Trần Huy Nam", "0962345678",
                uniByCode.get("HAUI"), Role.STUDENT));
        users.add(createUser("vitrungnguyen@haui.edu.vn", studentPass, "Vi Trung Nguyên", "0973456789",
                uniByCode.get("HAUI"), Role.STUDENT));
        users.add(createUser("buitienmanh@hust.edu.vn", studentPass, "Bùi Tiến Mạnh", "0984567890",
                uniByCode.get("HUST"), Role.STUDENT));
        users.add(createUser("nghiemduykhang@vnu.edu.vn", studentPass, "Nghiêm Duy Khang", "0915678901",
                uniByCode.get("VNU"), Role.STUDENT));
        users.add(createUser("leminhanh@neu.edu.vn", studentPass, "Lê Minh Anh", "0936789012",
                uniByCode.get("NEU"), Role.STUDENT));
        users.add(createUser("phamquanghuy@ptit.edu.vn", studentPass, "Phạm Quang Huy", "0947890123",
                uniByCode.get("PTIT"), Role.STUDENT));
        users.add(createUser("hoangthao@ftu.edu.vn", studentPass, "Hoàng Phương Thảo", "0358901234",
                uniByCode.get("FTU"), Role.STUDENT));
        users.add(createUser("dotuananh@huce.edu.vn", studentPass, "Đỗ Tuấn Anh", "0369012345",
                uniByCode.get("HUCE"), Role.STUDENT));
        users.add(createUser("vuthuha@utc.edu.vn", studentPass, "Vũ Thu Hà", "0371122334",
                uniByCode.get("UTC"), Role.STUDENT));
        users.add(createUser("dangkhanhlinh@hanu.edu.vn", studentPass, "Đặng Khánh Linh", "0382233445",
                uniByCode.get("HANU"), Role.STUDENT));
        users.add(createUser("ngothanhdat@tlu.edu.vn", studentPass, "Ngô Thành Đạt", "0393344556",
                uniByCode.get("TLU"), Role.STUDENT));
        users.add(createUser("tranthimai@tmu.edu.vn", studentPass, "Trần Thị Mai", "0864455667",
                uniByCode.get("TMU"), Role.STUDENT));
        users.add(createUser("nguyenbaolong@ajc.edu.vn", studentPass, "Nguyễn Bảo Long", "0885566778",
                uniByCode.get("AJC"), Role.STUDENT));
        // Suspicious seller account for report moderation demo
        users.add(createUser("seller.canhbao@sv.edu.vn", studentPass, "Trần Văn Kiên", "0909888777",
                uniByCode.get("HUST"), Role.STUDENT));

        return userRepository.saveAll(users);
    }

    private User createUser(String email, String hash, String name, String phone, University uni, Role role) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(hash);
        u.setFullName(name);
        u.setPhone(phone);
        u.setUniversity(uni);
        u.setRole(role);
        u.setStatus(UserStatus.ACTIVE);
        u.setEmailVerified(true);
        return u;
    }

    private record ItemTemplate(String title, String categorySlug, long minPrice, long maxPrice, String desc, boolean allowExchange) {}

    private List<Product> seedProducts(List<User> users, List<University> universities, List<Category> categories, int count) {
        Map<String, Category> catBySlug = new HashMap<>();
        for (Category c : categories) catBySlug.put(c.getSlug(), c);

        Map<String, University> uniByCode = new HashMap<>();
        for (University u : universities) uniByCode.put(u.getCode(), u);

        List<User> students = users.stream().filter(u -> u.getRole() == Role.STUDENT).toList();
        User mainDemoStudent = students.get(0); // sinhvien@haui.edu.vn
        User hustStudent = students.get(2);     // buitienmanh@hust.edu.vn
        User suspectSeller = students.get(students.size() - 1);

        Random rnd = new Random(202614L);
        Instant now = Instant.now();

        List<ItemTemplate> templates = List.of(
                // Books / Textbooks
                new ItemTemplate("Giáo trình Giải tích 1 (Kèm đề cương ôn thi)", "giao-trinh-sach-cu", 35_000, 65_000,
                        "Sách Giải tích 1 giữ rất cẩn thận, ít ghi chú bút chì, kèm 5 bộ đề thi giữa kỳ và cuối kỳ có lời giải chi tiết. Giao trực tiếp tại cổng trường hoặc ký túc xá.", true),
                new ItemTemplate("Giáo trình Giải tích 2 bản mới không rách", "giao-trinh-sach-cu", 40_000, 75_000,
                        "Học xong kỳ 2 nên thanh lý lại cho các bạn khóa dưới. Bìa đã bọc nilon sạch sẽ, còn nguyên phụ lục bài tập.", true),
                new ItemTemplate("Giáo trình C++ và Lập trình hướng đối tượng", "giao-trinh-sach-cu", 55_000, 120_000,
                        "Giáo trình C++ chuẩn ngành CNTT, trình bày rõ ràng từ cơ bản đến OOP, con trỏ, STL. Tặng kèm file slide bài giảng.", true),
                new ItemTemplate("Giáo trình Cấu trúc dữ liệu và Giải thuật", "giao-trinh-sach-cu", 60_000, 130_000,
                        "Sách chuyên ngành CNTT rất hay, có đánh dấu các thuật toán trọng tâm hay ra thi cuối kỳ.", true),
                new ItemTemplate("Sách Đại số tuyến tính + Tập bài tập mẫu", "giao-trinh-sach-cu", 30_000, 60_000,
                        "Combo 2 cuốn Đại số tuyến tính dành cho sinh viên năm nhất khối kỹ thuật và kinh tế.", true),
                new ItemTemplate("Giáo trình Kinh tế vi mô & vĩ mô bản chuẩn", "giao-trinh-sach-cu", 45_000, 95_000,
                        "Sách mới 95%, không bị nhàu nát, phù hợp sinh viên NEU, FTU, TMU. Có thể đổi lấy sách xác suất thống kê.", true),
                new ItemTemplate("Bộ đề luyện thi TOEIC ETS 2024-2026 kèm đáp án", "giao-trinh-sach-cu", 70_000, 140_000,
                        "Đã đạt mục tiêu 750+ TOEIC nên nhượng lại trọn bộ sách ETS in rõ nét, chưa khoanh đáp án vào sách.", true),
                new ItemTemplate("Giáo trình Cơ sở dữ liệu & SQL thực hành", "giao-trinh-sach-cu", 50_000, 110_000,
                        "Giáo trình học phần CSDL chuẩn, có nhiều ví dụ thiết kế ERD và truy vấn MySQL thực tế.", true),
                new ItemTemplate("Giáo trình Triết học Mác - Lênin bản cập nhật", "giao-trinh-sach-cu", 25_000, 50_000,
                        "Sách đại cương dùng chung các trường đại học Hà Nội, có highlight các ý chính dễ học thuộc.", true),
                new ItemTemplate("Giáo trình Xác suất thống kê ứng dụng", "giao-trinh-sach-cu", 40_000, 85_000,
                        "Tình trạng rất tốt, kèm bảng tra phân phối chuẩn và bài tập mẫu cuối chương.", true),

                // Electronics
                new ItemTemplate("Chuột không dây Logitech M331 Silent còn bảo hành", "thiet-bi-dien-tu", 140_000, 220_000,
                        "Chuột bấm cực êm phù hợp dùng trong thư viện và phòng trọ ban đêm. Pin dùng siêu trâu, còn đầu thu USB nguyên zin.", false),
                new ItemTemplate("Bàn phím cơ DareU EK87 Red Switch gõ êm", "thiet-bi-dien-tu", 280_000, 420_000,
                        "Lên đời bàn phím mới nên pass lại cho anh em sinh viên code đồ án. Đèn LED sáng đều, đã vệ sinh sạch sẽ.", false),
                new ItemTemplate("Tai nghe Bluetooth chụp tai Sony WH-CH520", "thiet-bi-dien-tu", 550_000, 790_000,
                        "Pin nghe liên tục cả tuần, kết nối ổn định, đệm tai còn rất mới không bong tróc. Bao test thoải mái tại trường.", false),
                new ItemTemplate("Laptop Dell Latitude 5410 Core i5 RAM 16GB SSD 256GB", "thiet-bi-dien-tu", 5_800_000, 7_200_000,
                        "Máy sinh viên CNTT dùng giữ gìn, chạy mượt IntelliJ, VS Code, Docker, không lỗi vặt. Kèm sạc zin và túi chống sốc.", false),
                new ItemTemplate("Màn hình rời LG 24 inch IPS Full HD 75Hz", "thiet-bi-dien-tu", 1_450_000, 1_950_000,
                        "Chuyển phòng trọ nên thanh lý màn hình phụ học code và thiết kế. Không điểm chết, đủ cáp HDMI và nguồn.", false),
                new ItemTemplate("Ổ cứng SSD NVMe 512GB tốc độ cao đọc ghi ổn định", "thiet-bi-dien-tu", 550_000, 780_000,
                        "Nâng cấp lên 1TB nên dư ra ổ 512GB sức khỏe 98% kiểm tra CrystalDiskInfo.", false),
                new ItemTemplate("Đế tản nhiệt laptop 5 quạt LED xanh mát lạnh", "thiet-bi-dien-tu", 90_000, 160_000,
                        "Phù hợp laptop 14-16 inch, có 2 cổng USB mở rộng và nấc điều chỉnh độ nghiêng chống mỏi cổ.", true),

                // Dorm / Household
                new ItemTemplate("Bàn học gấp gọn gỗ công nghiệp 60x40cm cho sinh viên", "do-gia-dung-phong-tro", 75_000, 130_000,
                        "Bàn có khe để iPad/điện thoại và khay để cốc nước, chân thép chắc chắn không lung lay.", true),
                new ItemTemplate("Quạt cây Senko 3 cấp độ gió chạy êm như mới", "do-gia-dung-phong-tro", 160_000, 260_000,
                        "Ra trường chuyển về quê nên pass gấp quạt cây đang dùng tốt, gió mát sâu, không kêu rè.", false),
                new ItemTemplate("Nồi cơm điện mini Sunhouse 1.2L dành cho 1-2 sinh viên", "do-gia-dung-phong-tro", 180_000, 290_000,
                        "Lòng nồi chống dính còn nguyên chưa trầy xước, nấu cơm ngon nhanh chín, tặng kèm muôi xới cơm.", false),
                new ItemTemplate("Đèn bàn học chống cận Rạng Đông ánh sáng vàng dịu", "do-gia-dung-phong-tro", 85_000, 150_000,
                        "Đèn cần linh hoạt xoay nhiều góc, bóng LED tiết kiệm điện, phù hợp ôn thi ban đêm không chói mắt.", true),
                new ItemTemplate("Kệ sách gỗ 4 tầng lắp ghép gọn gàng cho phòng trọ", "do-gia-dung-phong-tro", 130_000, 220_000,
                        "Để được hơn 40 cuốn giáo trình và đồ dùng cá nhân, tháo lắp dễ dàng chở bằng xe máy.", false),
                new ItemTemplate("Ấm siêu tốc inox 2 lớp Sunhouse 1.8L đun sôi nhanh", "do-gia-dung-phong-tro", 90_000, 160_000,
                        "Tự ngắt khi nước sôi, vỏ ngoài cách nhiệt chống bỏng, dùng pha mì và cà phê cực tiện.", false),

                // Bicycles
                new ItemTemplate("Xe đạp thể thao Galaxy A5 khung nhôm 21 tốc độ", "xe-dap-phuong-tien", 1_650_000, 2_450_000,
                        "Xe đi học hàng ngày từ KTX ra giảng đường, phanh đĩa ăn, lốp còn mới, tặng kèm khóa dây và chuông.", false),
                new ItemTemplate("Xe đạp mini Thống Nhất màu pastel bền bỉ", "xe-dap-phuong-tien", 750_000, 1_150_000,
                        "Có giỏ đựng balo rộng rãi và yên sau chắc chắn. Đã tra dầu xích chạy cực nhẹ.", false),
                new ItemTemplate("Mũ bảo hiểm 3/4 Royal có kính chắn gió mới 95%", "xe-dap-phuong-tien", 180_000, 280_000,
                        "Đội rất ít, lớp lót bên trong sạch thơm, kính trong không trầy xước.", false),
                new ItemTemplate("Khóa chữ U chống cắt lõi thép bọc silicon cho xe đạp", "xe-dap-phuong-tien", 95_000, 165_000,
                        "Kèm đủ 2 chìa khóa chống sao chép và giá gắn khung xe cực kỳ an toàn khi gửi xe ở trường.", false),
                new ItemTemplate("Bơm xe đạp cầm tay hợp kim nhôm gọn nhẹ có đồng hồ", "xe-dap-phuong-tien", 85_000, 145_000,
                        "Bơm được cả van xe đạp thể thao lẫn van xe máy, để vừa trong cốp hoặc balo.", true),

                // Study Tools
                new ItemTemplate("Máy tính cầm tay Casio fx-580VN X chính hãng còn tem", "dung-cu-hoc-tap", 380_000, 490_000,
                        "Hàng chính hãng Bitex còn nguyên tem chống giả, phím bấm nảy, pin khỏe, dùng được trong mọi kỳ thi đại học.", false),
                new ItemTemplate("Bộ Kit học Arduino UNO R3 + cảm biến đầy đủ", "dung-cu-hoc-tap", 220_000, 360_000,
                        "Làm xong đồ án môn Hệ thống nhúng nên pass lại hộp linh kiện: bo mạch UNO, breadboard, LED, dây cắm, cảm biến siêu âm.", true),
                new ItemTemplate("Bảng vẽ đồ họa Wacom Intuos S cho sinh viên thiết kế", "dung-cu-hoc-tap", 750_000, 1_100_000,
                        "Đủ bút cảm ứng và 3 ngòi dự phòng, kết nối USB ổn định với Windows và macOS.", false),
                new ItemTemplate("Bộ thước kỹ thuật & compa inox chuyên dụng vẽ cơ khí", "dung-cu-hoc-tap", 65_000, 125_000,
                        "Đủ thước thẳng 30cm, ê-ke, thước đo độ, compa kim loại hộp nhựa nguyên vẹn cho sinh viên kỹ thuật.", true),
                new ItemTemplate("Combo sổ tay bìa cứng A5 & bộ 6 bút highlight pastel", "dung-cu-hoc-tap", 55_000, 105_000,
                        "Giấy dày 100gsm không lem mực, bút nhớ dòng màu dịu mắt phục vụ ôn thi cuối kỳ.", true),

                // Fashion / Bags
                new ItemTemplate("Balo laptop 15.6 inch chống sốc chống thấm nước", "thoi-trang-sinh-vien", 120_000, 240_000,
                        "Ngăn đựng laptop đệm dày, nhiều ngăn phụ đựng sạc chuột và giáo trình, khóa kéo mượt.", true),
                new ItemTemplate("Áo khoác gió sinh viên nhẹ thoáng size L mặc 2 lần", "thoi-trang-sinh-vien", 90_000, 170_000,
                        "Form rộng thoải mái, cản gió tốt mùa thu đông Hà Nội, không xù lông.", true),
                new ItemTemplate("Balo vải Canvas màu be tối giản đi học siêu nhẹ", "thoi-trang-sinh-vien", 110_000, 190_000,
                        "Đựng vừa laptop 14 inch và 4 cuốn giáo trình, vải dày dặn giặt máy thoải mái.", true),
                new ItemTemplate("Giày Sneaker trắng cổ thấp sinh viên size 41 mới 95%", "thoi-trang-sinh-vien", 220_000, 360_000,
                        "Đi rất êm chân, dễ phối đồ đi học hàng ngày, đế chưa mòn, đã vệ sinh sạch sẽ.", false),
                new ItemTemplate("Túi Tote vải canvas dày có khóa kéo đựng sách vở", "thoi-trang-sinh-vien", 65_000, 120_000,
                        "Có ngăn nhỏ bên trong đựng thẻ sinh viên và chìa khóa, form đứng không bị nhão.", true),
                new ItemTemplate("Áo Hoodie nỉ bông form rộng unisex màu xanh navy", "thoi-trang-sinh-vien", 140_000, 230_000,
                        "Chất nỉ ấm áp không bai xù, mũ 2 lớp đứng form, phù hợp mặc mùa đông đi học.", false),

                // Sports / Hobby
                new ItemTemplate("Đàn Guitar Acoustic gỗ thông cho người mới tập", "the-thao-giai-tri", 650_000, 1_100_000,
                        "Action thấp bấm không đau tay, âm vang ấm, tặng kèm bao da 3 lớp, capo và phím gảy.", false),
                new ItemTemplate("Vợt cầu lông Yonex Astrox nhẹ tay đã căng lưới 10.5kg", "the-thao-giai-tri", 420_000, 750_000,
                        "Ít đánh nên pass lại cho bạn nào học thể chất cầu lông ở trường, tặng thêm 2 cuốn cán mới.", false),
                new ItemTemplate("Bóng rổ Spalding chính hãng size 7 độ nảy chuẩn", "the-thao-giai-tri", 240_000, 380_000,
                        "Bóng da PU bám tay chơi tốt cả sân xi măng ngoài trời lẫn sân trong nhà, tặng kèm kim bơm.", false),
                new ItemTemplate("Thảm tập Yoga TPE 2 lớp dày 6mm chống trượt kèm túi", "the-thao-giai-tri", 130_000, 220_000,
                        "Thảm còn rất mới, không mùi cao su, có dây buộc gọn dễ mang theo tới phòng tập hoặc ký túc xá.", false),
                new ItemTemplate("Bóng đá Động Lực size 5 sân cỏ nhân tạo bền đẹp", "the-thao-giai-tri", 180_000, 290_000,
                        "Khâu chắc chắn, giữ hơi tốt, phù hợp đá giải sinh viên và giao lưu cuối tuần.", false),
                new ItemTemplate("Bộ vợt bóng bàn 729 chính hãng kèm 3 quả bóng & bao da", "the-thao-giai-tri", 210_000, 340_000,
                        "Mặt vợt còn độ xoáy tốt, cán cầm chắc tay, học xong môn thể chất bóng bàn nên thanh lý.", false),

                // Exchange / Misc
                new ItemTemplate("Trao đổi combo Giáo trình Java + Cơ sở dữ liệu lấy sách Python", "do-trao-doi-khac", 0, 0,
                        "Mình có sẵn 2 cuốn Java và CSDL rất mới, muốn trao đổi ngang với bạn nào có sách Machine Learning hoặc Python.", true),
                new ItemTemplate("Trao đổi giá đỡ laptop nhôm lấy đèn bàn học chống cận", "do-trao-doi-khac", 0, 0,
                        "Dư 1 giá đỡ laptop nhôm gấp gọn còn mới 95%, ưu tiên trao đổi với sinh viên khu vực Cầu Giấy - Bắc Từ Liêm.", true),
                new ItemTemplate("Trao đổi bình giữ nhiệt Lock&Lock 500ml mới chưa dùng", "do-trao-doi-khac", 0, 0,
                        "Được tặng sinh nhật nhưng đã có bình khác, muốn đổi lấy giáo trình kinh tế hoặc đồ dùng phòng trọ.", true),
                new ItemTemplate("Trao đổi đồng hồ báo thức LED để bàn hiển thị nhiệt độ", "do-trao-doi-khac", 0, 0,
                        "Đồng hồ màn hình gương sang trọng, chạy pin hoặc cắm cáp USB, muốn đổi lấy chuột máy tính hoặc bàn phím.", true),
                new ItemTemplate("Trao đổi kệ gỗ nâng màn hình có ngăn kéo để đồ gọn gàng", "do-trao-doi-khac", 0, 0,
                        "Kệ gỗ chắc chắn giúp ngồi học đúng tư thế không mỏi cổ, muốn đổi lấy sách TOEIC hoặc balo sinh viên.", true),
                new ItemTemplate("Trao đổi hộp cơm giữ nhiệt 2 tầng inox 304 kèm túi giữ ấm", "do-trao-doi-khac", 0, 0,
                        "Hộp sạch đẹp giữ nóng 5 tiếng phù hợp mang cơm trưa lên giảng đường, nhận đổi đồ dùng học tập.", true)
        );

        List<Product> batch = new ArrayList<>(count);

        // Curated featured items first (guaranteed exact matches for TC06, TC08, TC09, TC11, TC13!)
        // 1-9: Guaranteed >= 8 "Giải tích" items (TC06) and HUST 50k-200k items (TC08)
        for (int i = 1; i <= 9; i++) {
            University uni = (i <= 5) ? uniByCode.get("HUST") : universities.get(i % universities.size());
            User seller = (i % 2 == 0) ? mainDemoStudent : hustStudent;
            long price = 50_000L + (i * 15_000L); // 65k - 185k (inside 50k - 200k!)
            String title = (i == 1)
                    ? "Sách Giải tích 1 - Bản chuẩn sinh viên Bách Khoa"
                    : "Giáo trình Giải tích " + ((i % 2) + 1) + " (Tập " + i + ") kèm đề cương ôn thi";
            // Only #1 is placed on Page 1; #2..#9 are placed 2-5 days earlier so Page 1 stays visually diverse
            Instant created = (i == 1)
                    ? now.minus(15, ChronoUnit.MINUTES)
                    : now.minus(2L + i, ChronoUnit.DAYS);
            Product p = buildProduct(
                    title,
                    "Giáo trình Giải tích bản in rõ nét, đầy đủ công thức và bài tập có lời giải. Giao dịch trực tiếp tại " + uni.getShortName() + ".",
                    price, ListingType.SELL, ProductCondition.LIKE_NEW_90, ProductStatus.AVAILABLE,
                    seller, catBySlug.get("giao-trinh-sach-cu"), uni,
                    created, 45L + i * 7L
            );
            batch.add(p);
        }

        // 10: Guaranteed "Giáo trình C++" card (TC09)
        batch.add(buildProduct(
                "Giáo trình C++ Toàn tập & Bài tập Lập trình hướng đối tượng",
                "Giáo trình C++ chuẩn dành cho sinh viên CNTT HaUI & HUST. Sách giữ mới 95%, có note mẹo tối ưu bộ nhớ và mẫu đề thi thực hành cuối kỳ.",
                85_000L, ListingType.SELL, ProductCondition.LIKE_NEW_90, ProductStatus.AVAILABLE,
                mainDemoStudent, catBySlug.get("giao-trinh-sach-cu"), uniByCode.get("HAUI"),
                now.minus(30, ChronoUnit.MINUTES), 186L
        ));

        // 11: Guaranteed suspicious listing for Admin moderation demo (>= 3 reports!)
        batch.add(buildProduct(
                "MacBook Pro M3 mới nguyên seal thanh lý gấp giá 1.500.000đ (Yêu cầu cọc trước)",
                "Cần tiền gấp bán thanh lý máy nguyên seal, ai mua chuyển khoản cọc trước 500k giữ máy rồi mình gửi ship.",
                1_500_000L, ListingType.SELL, ProductCondition.NEW_100, ProductStatus.AVAILABLE,
                suspectSeller, catBySlug.get("thiet-bi-dien-tu"), uniByCode.get("HUST"),
                now.minus(4, ChronoUnit.DAYS), 312L
        ));

        // 12: Another suspicious listing for report demo
        batch.add(buildProduct(
                "iPhone 16 Pro Max giá sinh viên 2 triệu - chuyển khoản trước giao sau",
                "Máy mới 100%, chỉ nhận chuyển khoản trước 200k phí vận chuyển không giao dịch trực tiếp.",
                2_000_000L, ListingType.SELL, ProductCondition.NEW_100, ProductStatus.AVAILABLE,
                suspectSeller, catBySlug.get("thiet-bi-dien-tu"), uniByCode.get("VNU"),
                now.minus(5, ChronoUnit.DAYS), 240L
        ));

        // 13-22: 10 diverse newest listings across all categories so Page 1 (12 cards) has 12 100% unique photos!
        batch.add(buildProduct(
                "Laptop Dell Latitude 5410 Core i5 RAM 16GB SSD 256GB (Kèm sạc zin)",
                "Máy sinh viên CNTT dùng giữ gìn, chạy mượt IntelliJ, VS Code, Docker, pin hơn 4 tiếng. Bao test trực tiếp tại trường.",
                6_200_000L, ListingType.SELL, ProductCondition.LIKE_NEW_90, ProductStatus.AVAILABLE,
                hustStudent, catBySlug.get("thiet-bi-dien-tu"), uniByCode.get("HUST"),
                now.minus(45, ChronoUnit.MINUTES), 218L
        ));
        batch.add(buildProduct(
                "Xe đạp thể thao Galaxy A5 khung nhôm 21 tốc độ đi học hàng ngày",
                "Xe đạp đi từ KTX ra giảng đường, phanh đĩa ăn, lốp còn rất mới, tặng kèm khóa dây và chuông.",
                1_850_000L, ListingType.SELL, ProductCondition.LIKE_NEW_90, ProductStatus.AVAILABLE,
                students.get(3), catBySlug.get("xe-dap-phuong-tien"), uniByCode.get("VNU"),
                now.minus(60, ChronoUnit.MINUTES), 164L
        ));
        batch.add(buildProduct(
                "Máy tính cầm tay Casio fx-580VN X chính hãng còn nguyên tem",
                "Hàng chính hãng Bitex còn tem chống giả, phím bấm nảy, pin khỏe, được mang vào mọi phòng thi đại học.",
                420_000L, ListingType.SELL, ProductCondition.LIKE_NEW_90, ProductStatus.AVAILABLE,
                students.get(4), catBySlug.get("dung-cu-hoc-tap"), uniByCode.get("NEU"),
                now.minus(75, ChronoUnit.MINUTES), 142L
        ));
        batch.add(buildProduct(
                "Bàn học gấp gọn gỗ công nghiệp kèm ghế & kệ sách phòng trọ",
                "Chuyển phòng trọ nên thanh lý trọn bộ bàn học rộng rãi chắc chắn, không lung lay, phù hợp sinh viên học bài.",
                290_000L, ListingType.SELL, ProductCondition.LIKE_NEW_90, ProductStatus.AVAILABLE,
                students.get(5), catBySlug.get("do-gia-dung-phong-tro"), uniByCode.get("PTIT"),
                now.minus(90, ChronoUnit.MINUTES), 129L
        ));
        batch.add(buildProduct(
                "Balo laptop 15.6 inch chống sốc chống thấm nước màu xám đậm",
                "Ngăn laptop đệm dày dặn, nhiều ngăn phụ đựng sạc chuột và giáo trình, khóa kéo mượt như mới.",
                195_000L, ListingType.SELL, ProductCondition.NEW_100, ProductStatus.AVAILABLE,
                students.get(6), catBySlug.get("thoi-trang-sinh-vien"), uniByCode.get("FTU"),
                now.minus(105, ChronoUnit.MINUTES), 118L
        ));
        batch.add(buildProduct(
                "Đàn Guitar Acoustic gỗ thông âm vang ấm tặng kèm bao da",
                "Action thấp bấm cực êm tay cho người mới tập, dây mới thay, tặng kèm capo và phím gảy.",
                780_000L, ListingType.SELL, ProductCondition.LIKE_NEW_90, ProductStatus.AVAILABLE,
                students.get(7), catBySlug.get("the-thao-giai-tri"), uniByCode.get("HUCE"),
                now.minus(120, ChronoUnit.MINUTES), 156L
        ));
        batch.add(buildProduct(
                "Nồi cơm điện mini Sunhouse 1.2L dành cho 1-2 sinh viên ở trọ",
                "Lòng nồi chống dính nguyên vẹn chưa trầy xước, nấu cơm chín đều nhanh gọn, tặng kèm muôi xới cơm.",
                210_000L, ListingType.SELL, ProductCondition.LIKE_NEW_90, ProductStatus.AVAILABLE,
                students.get(8), catBySlug.get("do-gia-dung-phong-tro"), uniByCode.get("UTC"),
                now.minus(135, ChronoUnit.MINUTES), 97L
        ));
        batch.add(buildProduct(
                "Tai nghe Bluetooth chụp tai Sony WH-CH520 pin trâu nghe êm",
                "Đệm tai còn nguyên không bong tróc, pin nghe cả tuần học online và nghe nhạc thư giãn cực ổn.",
                620_000L, ListingType.SELL, ProductCondition.LIKE_NEW_90, ProductStatus.AVAILABLE,
                students.get(9), catBySlug.get("thiet-bi-dien-tu"), uniByCode.get("HANU"),
                now.minus(150, ChronoUnit.MINUTES), 134L
        ));
        batch.add(buildProduct(
                "Bộ Kit thực hành Arduino UNO R3 + breadboard & cảm biến đầy đủ",
                "Hoàn thành đồ án Hệ thống nhúng nên pass lại hộp linh kiện còn mới, đầy đủ dây cắm, LED, điện trở.",
                260_000L, ListingType.SELL, ProductCondition.LIKE_NEW_90, ProductStatus.AVAILABLE,
                students.get(10), catBySlug.get("dung-cu-hoc-tap"), uniByCode.get("TLU"),
                now.minus(165, ChronoUnit.MINUTES), 112L
        ));
        batch.add(buildProduct(
                "Trao đổi giá đỡ laptop nhôm nguyên khối lấy sách chuyên ngành",
                "Giá đỡ tản nhiệt laptop gấp gọn cực chắc chắn, muốn trao đổi ngang với sách lập trình hoặc thiết kế.",
                0L, ListingType.EXCHANGE, ProductCondition.LIKE_NEW_90, ProductStatus.AVAILABLE,
                students.get(11), catBySlug.get("do-trao-doi-khac"), uniByCode.get("TMU"),
                now.minus(180, ChronoUnit.MINUTES), 89L
        ));

        // Generate remaining up to `count` (total 500 listings spread over last 45 days for Chart.js!)
        ProductCondition[] condValues = ProductCondition.values();
        while (batch.size() < count) {
            int idx = batch.size();
            ItemTemplate tpl = templates.get(idx % templates.size());
            Category cat = catBySlug.get(tpl.categorySlug());
            University uni = universities.get(idx % universities.size());
            User seller = students.get(idx % (students.size() - 1)); // keep regular students for normal items

            // Guarantee item #104 (index 103) belongs to demo student and is AVAILABLE for TC11!
            boolean isP104 = (idx == 103);
            if (isP104) {
                seller = mainDemoStudent;
                uni = uniByCode.get("HAUI");
            }

            boolean isExchange = !isP104 && (tpl.maxPrice() == 0 || (tpl.allowExchange() && idx % 11 == 0));
            ListingType type = isExchange ? ListingType.EXCHANGE : ListingType.SELL;
            long price = 0L;
            if (!isExchange) {
                long span = Math.max(10_000L, tpl.maxPrice() - tpl.minPrice());
                long step = 5_000L;
                long rawPrice = tpl.minPrice() + (Math.abs(rnd.nextLong()) % span);
                price = Math.max(15_000L, (rawPrice / step) * step);
            }

            ProductCondition cond = condValues[idx % condValues.length];
            ProductStatus status = ProductStatus.AVAILABLE;
            if (!isP104) {
                // Realistic status distribution (~78% AVAILABLE, ~17% SOLD, ~3% HIDDEN, ~2% LOCKED)
                int mod = idx % 100;
                if (mod >= 80 && mod < 96) {
                    status = ProductStatus.SOLD;
                } else if (mod >= 96 && mod < 98) {
                    status = ProductStatus.HIDDEN;
                } else if (mod >= 98) {
                    status = ProductStatus.LOCKED;
                }
            }

            // Spread createdAt over last 45 days (always >= 2 days ago so curated 12 unique items stay on Page 1)
            long daysAgo = (idx < 70) ? (2 + (idx % 6)) : (idx < 360 ? (3 + (idx % 27)) : (30 + (idx % 16)));
            long hoursOffset = rnd.nextInt(23);
            Instant createdAt = now.minus(daysAgo, ChronoUnit.DAYS).minus(hoursOffset, ChronoUnit.HOURS);

            String variantSuffix = switch (idx % 5) {
                case 0 -> " - Khu vực " + uni.getCode();
                case 1 -> " (Pass nhanh trong tuần)";
                case 2 -> " - Giá sinh viên";
                case 3 -> " (Còn mới, xem trực tiếp)";
                default -> "";
            };

            String title = isP104
                    ? "Bàn học gấp gọn sinh viên + Đèn học chống cận (Combo KTX HaUI)"
                    : tpl.title() + variantSuffix;

            Product p = buildProduct(
                    title,
                    tpl.desc() + " Liên hệ xem đồ trực tiếp quanh khu vực " + uni.getAddress() + ".",
                    price, type, cond, status,
                    seller, cat, uni, createdAt, 12L + rnd.nextInt(260)
            );
            if (status == ProductStatus.LOCKED) {
                p.setLockReason("Vi phạm quy định đăng sai giá thực tế");
            }
            batch.add(p);
        }

        List<Product> saved = productRepository.saveAll(batch);
        // Assign human-readable #P{id} codes (ensuring #P104 exists for TC11!)
        for (Product p : saved) {
            p.setCode("#P" + p.getId());
        }
        return productRepository.saveAll(saved);
    }

    private Product buildProduct(
            String title,
            String desc,
            long price,
            ListingType type,
            ProductCondition condition,
            ProductStatus status,
            User seller,
            Category category,
            University university,
            Instant createdAt,
            long views) {

        Product p = new Product();
        p.setTitle(title);
        p.setDescription(desc);
        p.setPrice(price);
        p.setListingType(type);
        p.setCondition(condition);
        p.setStatus(status);
        p.setSeller(seller);
        p.setCategory(category);
        p.setUniversity(university);
        p.setViewCount(views);
        p.setCreatedAt(createdAt);
        p.setUpdatedAt(createdAt);
        p.setSearchText(TextNormalizer.buildProductSearchText(
                title, desc, category.getName(), university.getCode(), university.getName()));

        // Attach 3 distinct local JPEG photos stored in /images/products/ (zero external network required)
        List<String> localPhotos = resolveLocalPhotos(category.getSlug(), title, Math.abs(title.hashCode()));
        for (int i = 0; i < localPhotos.size(); i++) {
            p.addImage(new ProductImage(localPhotos.get(i), i, i == 0));
        }
        return p;
    }

    /**
     * Maps EVERY distinct product name 1-to-1 to its own unique image stored in root ./images/products/.
     * Different product names NEVER share the same primary image.
     */
    private List<String> resolveLocalPhotos(String slug, String title, int seed) {
        String lower = title != null ? title.toLowerCase(Locale.ROOT) : "";

        // 1. Textbooks & Study Books (10 distinct book titles -> 10 unique book cover JPGs)
        if (lower.contains("giải tích 2")) {
            return List.of("/images/products/item-giai-tich-2.jpg", "/images/products/sach-giai-tich.jpg", "/images/products/giao-trinh-bia-cung.jpg");
        }
        if (lower.contains("giải tích")) {
            return List.of("/images/products/item-giai-tich-1.jpg", "/images/products/sach-giai-tich.jpg", "/images/products/giao-trinh-so-tay.jpg");
        }
        if (lower.contains("c++")) {
            return List.of("/images/products/item-giao-trinh-cpp.jpg", "/images/products/giao-trinh-bia-cung.jpg", "/images/products/giao-trinh-so-tay.jpg");
        }
        if (lower.contains("cấu trúc dữ liệu")) {
            return List.of("/images/products/item-ctdl-gt.jpg", "/images/products/giao-trinh-bia-cung.jpg", "/images/products/sach-giai-tich.jpg");
        }
        if (lower.contains("đại số tuyến tính")) {
            return List.of("/images/products/item-dai-so-tt.jpg", "/images/products/sach-giai-tich.jpg", "/images/products/giao-trinh-so-tay.jpg");
        }
        if (lower.contains("kinh tế vi mô")) {
            return List.of("/images/products/item-kinh-te-vi-mo.jpg", "/images/products/giao-trinh-so-tay.jpg", "/images/products/sach-giai-tich.jpg");
        }
        if (lower.contains("toeic")) {
            return List.of("/images/products/item-toeic-ets.jpg", "/images/products/giao-trinh-bia-cung.jpg", "/images/products/sach-giai-tich.jpg");
        }
        if (lower.contains("trao đổi combo giáo trình java")) {
            return List.of("/images/products/do-trao-doi-khac.jpg", "/images/products/giao-trinh-bia-cung.jpg", "/images/products/item-csdl-sql.jpg");
        }
        if (lower.contains("cơ sở dữ liệu")) {
            return List.of("/images/products/item-csdl-sql.jpg", "/images/products/giao-trinh-bia-cung.jpg", "/images/products/giao-trinh-so-tay.jpg");
        }
        if (lower.contains("triết học")) {
            return List.of("/images/products/item-triet-hoc.jpg", "/images/products/sach-giai-tich.jpg", "/images/products/giao-trinh-bia-cung.jpg");
        }
        if (lower.contains("xác suất")) {
            return List.of("/images/products/item-xac-suat-tk.jpg", "/images/products/giao-trinh-so-tay.jpg", "/images/products/sach-giai-tich.jpg");
        }

        // 2. Electronics (every distinct device -> its own unique image; check Laptop before SSD!)
        if (lower.contains("macbook")) {
            return List.of("/images/products/item-macbook-m3.jpg", "/images/products/laptop-sinh-vien.jpg", "/images/products/tui-chong-soc-sac.jpg");
        }
        if (lower.contains("iphone")) {
            return List.of("/images/products/item-iphone-16.jpg", "/images/products/tai-nghe-phu-kien.jpg", "/images/products/tui-chong-soc-sac.jpg");
        }
        if (lower.contains("laptop dell")) {
            return List.of("/images/products/laptop-ultrabook.jpg", "/images/products/laptop-sinh-vien.jpg", "/images/products/tui-chong-soc-sac.jpg");
        }
        if (lower.contains("chuột không dây")) {
            return List.of("/images/products/item-chuot-logitech.jpg", "/images/products/tai-nghe-phu-kien.jpg", "/images/products/tui-chong-soc-sac.jpg");
        }
        if (lower.contains("bàn phím cơ")) {
            return List.of("/images/products/item-ban-phim-co.jpg", "/images/products/tai-nghe-phu-kien.jpg", "/images/products/laptop-sinh-vien.jpg");
        }
        if (lower.contains("tai nghe bluetooth")) {
            return List.of("/images/products/tai-nghe-bluetooth.jpg", "/images/products/tai-nghe-phu-kien.jpg", "/images/products/tui-chong-soc-sac.jpg");
        }
        if (lower.contains("màn hình rời")) {
            return List.of("/images/products/item-man-hinh-lg.jpg", "/images/products/laptop-sinh-vien.jpg", "/images/products/laptop-ultrabook.jpg");
        }
        if (lower.contains("ổ cứng ssd")) {
            return List.of("/images/products/item-ssd-nvme.jpg", "/images/products/tui-chong-soc-sac.jpg", "/images/products/laptop-ultrabook.jpg");
        }
        if (lower.contains("đế tản nhiệt")) {
            return List.of("/images/products/item-de-tan-nhiet.jpg", "/images/products/gia-do-laptop.jpg", "/images/products/laptop-sinh-vien.jpg");
        }

        // 3. Dorm / Household items (6 distinct items -> 6 unique real photos)
        if (lower.contains("trao đổi") && (lower.contains("giá đỡ") || lower.contains("đèn bàn"))) {
            return List.of("/images/products/gia-do-laptop.jpg", "/images/products/do-trao-doi-khac.jpg", "/images/products/den-ban-hoc.jpg");
        }
        if (lower.contains("nồi cơm điện")) {
            return List.of("/images/products/noi-com-dien.jpg", "/images/products/gia-dung-phong-tro.jpg", "/images/products/gia-dung-phong-tro-2.jpg");
        }
        if (lower.contains("ấm siêu tốc")) {
            return List.of("/images/products/am-sieu-toc.jpg", "/images/products/gia-dung-phong-tro.jpg", "/images/products/gia-dung-phong-tro-2.jpg");
        }
        if (lower.contains("quạt cây")) {
            return List.of("/images/products/quat-dien.jpg", "/images/products/gia-dung-phong-tro.jpg", "/images/products/ban-hoc-phong-tro.jpg");
        }
        if (lower.contains("đèn bàn học") && !lower.contains("bàn học gấp gọn")) {
            return List.of("/images/products/den-ban-hoc.jpg", "/images/products/ban-hoc-phong-tro.jpg", "/images/products/ban-hoc-phong-tro-2.jpg");
        }
        if (lower.contains("kệ sách gỗ")) {
            return List.of("/images/products/ke-sach-go.jpg", "/images/products/ban-hoc-phong-tro.jpg", "/images/products/ban-hoc-phong-tro-2.jpg");
        }
        if (lower.contains("combo ktx haui")) {
            return List.of("/images/products/ban-hoc-phong-tro-2.jpg", "/images/products/den-ban-hoc.jpg", "/images/products/ban-hoc-phong-tro.jpg");
        }
        if (lower.contains("bàn học gấp gọn")) {
            return List.of("/images/products/ban-hoc-phong-tro.jpg", "/images/products/ke-sach-go.jpg", "/images/products/den-ban-hoc.jpg");
        }

        // 4. Bicycles & Vehicles (5 distinct items -> 5 unique images)
        if (lower.contains("xe đạp thể thao")) {
            return List.of("/images/products/xe-dap-sinh-vien.jpg", "/images/products/xe-dap-chi-tiet.jpg", "/images/products/xe-dap-sinh-vien-2.jpg");
        }
        if (lower.contains("xe đạp mini")) {
            return List.of("/images/products/item-xe-dap-mini.jpg", "/images/products/xe-dap-chi-tiet.jpg", "/images/products/xe-dap-sinh-vien.jpg");
        }
        if (lower.contains("mũ bảo hiểm")) {
            return List.of("/images/products/item-mu-bao-hiem.jpg", "/images/products/xe-dap-chi-tiet.jpg", "/images/products/xe-dap-sinh-vien.jpg");
        }
        if (lower.contains("khóa chữ u")) {
            return List.of("/images/products/item-khoa-xe.jpg", "/images/products/xe-dap-chi-tiet.jpg", "/images/products/xe-dap-sinh-vien.jpg");
        }
        if (lower.contains("bơm xe đạp")) {
            return List.of("/images/products/item-bom-xe.jpg", "/images/products/xe-dap-chi-tiet.jpg", "/images/products/xe-dap-sinh-vien.jpg");
        }

        // 5. Study Tools (5 distinct items -> 5 unique images)
        if (lower.contains("casio")) {
            return List.of("/images/products/may-tinh-casio.jpg", "/images/products/dung-cu-hoc-tap.jpg", "/images/products/dung-cu-ve.jpg");
        }
        if (lower.contains("arduino")) {
            return List.of("/images/products/bo-kit-arduino.jpg", "/images/products/dung-cu-hoc-tap.jpg", "/images/products/dung-cu-hoc-tap-2.jpg");
        }
        if (lower.contains("wacom") || lower.contains("bảng vẽ")) {
            return List.of("/images/products/item-bang-ve-wacom.jpg", "/images/products/dung-cu-ve.jpg", "/images/products/dung-cu-hoc-tap.jpg");
        }
        if (lower.contains("bộ thước") || lower.contains("compa")) {
            return List.of("/images/products/dung-cu-ve.jpg", "/images/products/dung-cu-hoc-tap.jpg", "/images/products/may-tinh-casio.jpg");
        }
        if (lower.contains("sổ tay") || lower.contains("highlight")) {
            return List.of("/images/products/item-so-tay-but.jpg", "/images/products/giao-trinh-so-tay.jpg", "/images/products/dung-cu-hoc-tap.jpg");
        }

        // 6. Fashion & Backpacks (6 distinct items -> 6 unique images)
        if (lower.contains("áo khoác gió")) {
            return List.of("/images/products/ao-khoac-gio.jpg", "/images/products/balo-thoi-trang.jpg", "/images/products/balo-thoi-trang-2.jpg");
        }
        if (lower.contains("balo vải canvas")) {
            return List.of("/images/products/balo-canvas.jpg", "/images/products/balo-laptop.jpg", "/images/products/balo-thoi-trang.jpg");
        }
        if (lower.contains("balo laptop")) {
            return List.of("/images/products/balo-laptop.jpg", "/images/products/balo-thoi-trang.jpg", "/images/products/balo-canvas.jpg");
        }
        if (lower.contains("sneaker") || lower.contains("giày")) {
            return List.of("/images/products/item-giay-sneaker.jpg", "/images/products/balo-thoi-trang.jpg", "/images/products/ao-khoac-gio.jpg");
        }
        if (lower.contains("túi tote")) {
            return List.of("/images/products/item-tui-tote.jpg", "/images/products/balo-canvas.jpg", "/images/products/balo-laptop.jpg");
        }
        if (lower.contains("hoodie")) {
            return List.of("/images/products/item-ao-hoodie.jpg", "/images/products/ao-khoac-gio.jpg", "/images/products/balo-thoi-trang.jpg");
        }

        // 7. Sports & Hobby (6 distinct single-item images — no mixed guitar/racket!)
        if (lower.contains("vợt cầu lông")) {
            return List.of("/images/products/item-vot-cau-long.jpg", "/images/products/vot-cau-long.jpg", "/images/products/guitar-the-thao-2.jpg");
        }
        if (lower.contains("guitar")) {
            return List.of("/images/products/item-dan-guitar.jpg", "/images/products/dan-guitar.jpg", "/images/products/guitar-the-thao.jpg");
        }
        if (lower.contains("bóng rổ")) {
            return List.of("/images/products/item-bong-ro.jpg", "/images/products/guitar-the-thao.jpg", "/images/products/item-vot-cau-long.jpg");
        }
        if (lower.contains("thảm tập yoga")) {
            return List.of("/images/products/item-tham-yoga.jpg", "/images/products/guitar-the-thao.jpg", "/images/products/item-bong-ro.jpg");
        }
        if (lower.contains("bóng đá")) {
            return List.of("/images/products/item-bong-da.jpg", "/images/products/item-bong-ro.jpg", "/images/products/guitar-the-thao.jpg");
        }
        if (lower.contains("bóng bàn")) {
            return List.of("/images/products/item-vot-bong-ban.jpg", "/images/products/item-vot-cau-long.jpg", "/images/products/guitar-the-thao.jpg");
        }

        // 8. Exchange / Misc (6 distinct items -> 6 unique images)
        if (lower.contains("bình giữ nhiệt")) {
            return List.of("/images/products/item-binh-giu-nhiet.jpg", "/images/products/do-trao-doi-khac.jpg", "/images/products/gia-do-laptop.jpg");
        }
        if (lower.contains("đồng hồ báo thức")) {
            return List.of("/images/products/item-dong-ho-led.jpg", "/images/products/do-trao-doi-khac.jpg", "/images/products/den-ban-hoc.jpg");
        }
        if (lower.contains("kệ gỗ nâng màn hình")) {
            return List.of("/images/products/item-ke-man-hinh.jpg", "/images/products/ke-sach-go.jpg", "/images/products/ban-hoc-phong-tro.jpg");
        }
        if (lower.contains("hộp cơm giữ nhiệt")) {
            return List.of("/images/products/item-hop-com.jpg", "/images/products/noi-com-dien.jpg", "/images/products/do-trao-doi-khac.jpg");
        }

        // Fallback by category
        return List.of("/images/products/do-trao-doi-khac.jpg", "/images/products/gia-do-laptop.jpg", "/images/products/ban-hoc-phong-tro.jpg");
    }

    private void seedReports(List<User> users, List<Product> products) {
        if (reportRepository.count() > 0 || products.size() < 20) return;
        List<User> students = users.stream().filter(u -> u.getRole() == Role.STUDENT).toList();
        Product scamProduct1 = products.get(10); // MacBook scam listing
        Product scamProduct2 = products.get(11); // iPhone scam listing
        Product otherProduct = products.get(15);

        List<Report> reports = new ArrayList<>();
        // 4 reports on scamProduct1 -> crosses >= 3 high-priority threshold!
        reports.add(makeReport(scamProduct1, students.get(0), ReportReason.SCAM,
                "Yêu cầu chuyển khoản cọc trước 500k khi chưa xem máy, có dấu hiệu lừa đảo sinh viên."));
        reports.add(makeReport(scamProduct1, students.get(1), ReportReason.SCAM,
                "Giá 1.5 triệu cho MacBook M3 hoàn toàn phi thực tế, đề nghị Admin kiểm tra và khóa tin."));
        reports.add(makeReport(scamProduct1, students.get(2), ReportReason.WRONG_PRICE_CATEGORY,
                "Đăng giá ảo để câu kéo chuyển khoản đặt cọc ngoài nền tảng."));
        reports.add(makeReport(scamProduct1, students.get(3), ReportReason.SCAM,
                "Nhắn Zalo từ chối gặp trực tiếp tại trường HUST, chỉ đòi cọc trước."));

        // 3 reports on scamProduct2 -> also crosses >= 3 threshold!
        reports.add(makeReport(scamProduct2, students.get(4), ReportReason.SCAM,
                "Yêu cầu chuyển khoản trước 200k phí ship mới giao hàng."));
        reports.add(makeReport(scamProduct2, students.get(5), ReportReason.FAKE_ITEM,
                "Nghi ngờ hàng giả / bài đăng lừa đảo không có sản phẩm thật."));
        reports.add(makeReport(scamProduct2, students.get(6), ReportReason.SCAM,
                "Không chịu giao dịch trực tiếp ở Xuân Thủy dù để trường ĐH Quốc Gia."));

        // 1 normal pending report
        reports.add(makeReport(otherProduct, students.get(7), ReportReason.WRONG_PRICE_CATEGORY,
                "Sản phẩm ghi tình trạng mới 100% nhưng mô tả ghi đã sử dụng 1 học kỳ."));

        reportRepository.saveAll(reports);
    }

    private Report makeReport(Product product, User reporter, ReportReason reason, String desc) {
        Report r = new Report();
        r.setProduct(product);
        r.setReporter(reporter);
        r.setReason(reason);
        r.setDescription(desc);
        r.setStatus(ReportStatus.PENDING);
        return r;
    }
}
