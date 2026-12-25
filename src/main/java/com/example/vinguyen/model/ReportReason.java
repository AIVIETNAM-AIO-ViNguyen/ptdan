package com.example.vinguyen.model;

public enum ReportReason {
    SCAM("Lừa đảo"),
    FAKE_ITEM("Hàng giả / Không đúng mô tả"),
    WRONG_PRICE_CATEGORY("Sai danh mục / Giá ảo"),
    SPAM_OFFENSIVE("Spam / Nội dung phản cảm"),
    OTHER("Lý do khác");

    private final String label;

    ReportReason(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
