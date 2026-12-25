package com.example.vinguyen.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.Map;

/**
 * Serves crisp, zero-latency studio-styled SVG product visuals for seeded items across all 8 categories
 * and 3 angles per item (so the US07 multi-image slider works smoothly offline without broken external links).
 */
@RestController
public class ProductArtController {

    private record Theme(String bg1, String bg2, String accent, String label, String iconSvg) {}

    private static final Map<String, Theme> THEMES = Map.of(
            "giao-trinh-sach-cu", new Theme("#eef2ff", "#dbeafe", "#2563eb", "GIÁO TRÌNH &amp; SÁCH CŨ",
                    "<rect x='235' y='125' width='170' height='215' rx='14' fill='#1d4ed8' opacity='0.14' transform='rotate(-6 320 230)'/>"
                    + "<rect x='245' y='118' width='170' height='215' rx='14' fill='#ffffff' stroke='#2563eb' stroke-width='6'/>"
                    + "<rect x='245' y='118' width='34' height='215' rx='6' fill='#2563eb'/>"
                    + "<line x1='300' y1='170' x2='390' y2='170' stroke='#93c5fd' stroke-width='10' stroke-linecap='round'/>"
                    + "<line x1='300' y1='202' x2='375' y2='202' stroke='#cbd5e1' stroke-width='8' stroke-linecap='round'/>"
                    + "<line x1='300' y1='230' x2='360' y2='230' stroke='#cbd5e1' stroke-width='8' stroke-linecap='round'/>"
                    + "<circle cx='372' cy='286' r='22' fill='#eff6ff' stroke='#2563eb' stroke-width='4'/>"
                    + "<path d='M363 286l6 6 13-13' fill='none' stroke='#2563eb' stroke-width='4' stroke-linecap='round' stroke-linejoin='round'/>"),
            "thiet-bi-dien-tu", new Theme("#ecfeff", "#e0f2fe", "#0284c7", "THIẾT BỊ ĐIỆN TỬ",
                    "<rect x='205' y='132' width='230' height='152' rx='14' fill='#0f172a' stroke='#0284c7' stroke-width='6'/>"
                    + "<rect x='220' y='147' width='200' height='122' rx='6' fill='#38bdf8' opacity='0.22'/>"
                    + "<path d='M180 296h280l-18 24H198z' fill='#334155'/>"
                    + "<rect x='290' y='303' width='60' height='6' rx='3' fill='#94a3b8'/>"
                    + "<path d='M260 220l26-26 24 20 44-42 26 24' fill='none' stroke='#38bdf8' stroke-width='6' stroke-linecap='round' stroke-linejoin='round'/>"),
            "do-gia-dung-phong-tro", new Theme("#fef3c7", "#ffedd5", "#d97706", "ĐỒ GIA DỤNG PHÒNG TRỌ",
                    "<path d='M210 220L320 130l110 90' fill='none' stroke='#d97706' stroke-width='10' stroke-linecap='round' stroke-linejoin='round'/>"
                    + "<rect x='238' y='210' width='164' height='118' rx='12' fill='#ffffff' stroke='#d97706' stroke-width='6'/>"
                    + "<rect x='295' y='254' width='50' height='74' rx='6' fill='#fde68a' stroke='#d97706' stroke-width='4'/>"
                    + "<circle cx='320' cy='180' r='14' fill='#f59e0b'/>"),
            "xe-dap-phuong-tien", new Theme("#ecfdf5", "#d1fae5", "#059669", "XE ĐẠP &amp; PHƯƠNG TIỆN",
                    "<circle cx='242' cy='272' r='48' fill='none' stroke='#059669' stroke-width='8'/>"
                    + "<circle cx='398' cy='272' r='48' fill='none' stroke='#059669' stroke-width='8'/>"
                    + "<path d='M242 272l52-84h72l32 84m-104-84l26 84h78' fill='none' stroke='#047857' stroke-width='7' stroke-linecap='round' stroke-linejoin='round'/>"
                    + "<line x1='276' y1='174' x2='310' y2='174' stroke='#0f172a' stroke-width='8' stroke-linecap='round'/>"
                    + "<path d='M366 188l18-26h22' fill='none' stroke='#0f172a' stroke-width='7' stroke-linecap='round'/>"),
            "dung-cu-hoc-tap", new Theme("#f3e8ff", "#ede9fe", "#7c3aed", "DỤNG CỤ HỌC TẬP",
                    "<rect x='246' y='124' width='148' height='208' rx='18' fill='#ffffff' stroke='#7c3aed' stroke-width='6'/>"
                    + "<rect x='266' y='146' width='108' height='48' rx='8' fill='#ede9fe' stroke='#7c3aed' stroke-width='3'/>"
                    + "<circle cx='284' cy='226' r='12' fill='#7c3aed'/><circle cx='320' cy='226' r='12' fill='#a78bfa'/><circle cx='356' cy='226' r='12' fill='#a78bfa'/>"
                    + "<circle cx='284' cy='264' r='12' fill='#a78bfa'/><circle cx='320' cy='264' r='12' fill='#a78bfa'/><circle cx='356' cy='264' r='12' fill='#7c3aed'/>"
                    + "<rect x='272' y='292' width='96' height='20' rx='10' fill='#7c3aed'/>"),
            "thoi-trang-sinh-vien", new Theme("#fce7f3", "#ffe4e6", "#db2777", "THỜI TRANG &amp; BALO",
                    "<path d='M280 156c0-24 18-40 40-40s40 16 40 40' fill='none' stroke='#db2777' stroke-width='8' stroke-linecap='round'/>"
                    + "<rect x='232' y='156' width='176' height='176' rx='28' fill='#ffffff' stroke='#db2777' stroke-width='6'/>"
                    + "<rect x='262' y='224' width='116' height='74' rx='14' fill='#fbcfe8' stroke='#db2777' stroke-width='4'/>"
                    + "<line x1='282' y1='252' x2='358' y2='252' stroke='#db2777' stroke-width='5' stroke-linecap='round'/>"),
            "the-thao-giai-tri", new Theme("#fef2f2", "#fee2e2", "#dc2626", "THỂ THAO &amp; GIẢI TRÍ",
                    "<circle cx='320' cy='228' r='82' fill='#ffffff' stroke='#dc2626' stroke-width='7'/>"
                    + "<path d='M240 228h160M320 146v164M262 170c32 32 32 84 0 116M378 170c-32 32-32 84 0 116' fill='none' stroke='#ef4444' stroke-width='5'/>"),
            "do-trao-doi-khac", new Theme("#f0fdfa", "#ccfbf1", "#0d9488", "TRAO ĐỔI ĐỒ SINH VIÊN",
                    "<path d='M235 200h150l-34-34' fill='none' stroke='#0d9488' stroke-width='10' stroke-linecap='round' stroke-linejoin='round'/>"
                    + "<path d='M405 262H255l34 34' fill='none' stroke='#0f766e' stroke-width='10' stroke-linecap='round' stroke-linejoin='round'/>"
                    + "<circle cx='320' cy='231' r='22' fill='#ccfbf1' stroke='#0d9488' stroke-width='4'/>")
    );

    @GetMapping(value = "/images/cat-{slug}-{variant}.svg", produces = "image/svg+xml")
    public ResponseEntity<String> categoryImage(@PathVariable String slug, @PathVariable int variant) {
        Theme t = THEMES.getOrDefault(slug, THEMES.get("do-trao-doi-khac"));
        String angleBadge = switch (variant) {
            case 2 -> "Góc chụp cận cảnh";
            case 3 -> "Ảnh thực tế &amp; phụ kiện";
            default -> "Ảnh chính sản phẩm";
        };
        String shift = switch (variant) {
            case 2 -> "translate(18, -8) scale(1.06)";
            case 3 -> "translate(-16, 6) scale(0.95)";
            default -> "translate(0, 0)";
        };
        String svg = """
                <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 640 480" width="640" height="480">
                  <defs>
                    <linearGradient id="bg" x1="0" y1="0" x2="1" y2="1">
                      <stop offset="0%%" stop-color="%s"/>
                      <stop offset="100%%" stop-color="%s"/>
                    </linearGradient>
                  </defs>
                  <rect width="640" height="480" fill="url(#bg)"/>
                  <circle cx="550" cy="85" r="110" fill="%s" opacity="0.08"/>
                  <circle cx="95" cy="400" r="130" fill="%s" opacity="0.07"/>
                  <g transform="%s">%s</g>
                  <rect x="28" y="28" width="150" height="34" rx="17" fill="#ffffff" opacity="0.92"/>
                  <text x="103" y="50" text-anchor="middle" font-family="system-ui, -apple-system, sans-serif" font-size="13" font-weight="700" fill="%s">UniTrade Verified</text>
                  <rect x="434" y="28" width="178" height="34" rx="17" fill="%s" opacity="0.14"/>
                  <text x="523" y="50" text-anchor="middle" font-family="system-ui, -apple-system, sans-serif" font-size="13" font-weight="600" fill="%s">%s</text>
                  <rect x="145" y="388" width="350" height="44" rx="22" fill="#ffffff" opacity="0.92"/>
                  <text x="320" y="416" text-anchor="middle" font-family="system-ui, -apple-system, sans-serif" font-size="15" font-weight="700" letter-spacing="0.6" fill="#0f172a">%s</text>
                </svg>
                """.formatted(t.bg1(), t.bg2(), t.accent(), t.accent(), shift, t.iconSvg(), t.accent(), t.accent(), t.accent(), angleBadge, t.label());

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("image/svg+xml;charset=UTF-8"))
                .cacheControl(CacheControl.maxAge(Duration.ofHours(24)).cachePublic())
                .body(svg);
    }

    @GetMapping(value = "/images/placeholder-item.svg", produces = "image/svg+xml")
    public ResponseEntity<String> placeholder() {
        return categoryImage("do-trao-doi-khac", 1);
    }
}
