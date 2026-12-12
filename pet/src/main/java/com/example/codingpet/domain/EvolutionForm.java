package com.example.codingpet.domain;

public enum EvolutionForm {

    EGG("初始形态"),
    COFFEE_KNIGHT("咖啡骑士"),
    DB_CAT("库管猫"),
    DOC_MASTER("文档大师");

    private final String displayName;

    EvolutionForm(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
