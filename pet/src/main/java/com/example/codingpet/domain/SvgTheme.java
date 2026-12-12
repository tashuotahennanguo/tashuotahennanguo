package com.example.codingpet.domain;

import java.util.Locale;

public enum SvgTheme {

    DARK,
    LIGHT;

    public static SvgTheme fromRaw(String raw) {
        if (raw == null || raw.isBlank()) {
            return DARK;
        }
        return "light".equals(raw.trim().toLowerCase(Locale.ROOT)) ? LIGHT : DARK;
    }
}
