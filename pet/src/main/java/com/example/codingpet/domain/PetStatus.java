package com.example.codingpet.domain;

public enum PetStatus {

    NORMAL("正常"),
    HAPPY("开心"),
    TIRED("熬夜爆肝"),
    SICK("线上着火"),
    HUNGRY("饥饿"),
    RUNAWAY("离家出走");

    private final String displayName;

    PetStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
