package com.example.vinguyen.model;

public enum ProductCondition {
    NEW_100("Mới 100%"),
    LIKE_NEW_90("Như mới (90-99%)"),
    USED_70("Đã sử dụng (70-89%)"),
    OLD("Cũ (<70%)");

    private final String label;

    ProductCondition(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
