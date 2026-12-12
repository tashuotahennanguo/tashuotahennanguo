package com.example.codingpet.service;

import com.example.codingpet.domain.EvolutionForm;
import com.example.codingpet.domain.PetState;
import com.example.codingpet.domain.PetStatus;
import com.example.codingpet.domain.SvgTheme;
import freemarker.template.Configuration;
import freemarker.template.Template;
import freemarker.template.TemplateException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class SvgRendererService {

    private static final Logger log = LoggerFactory.getLogger(SvgRendererService.class);

    static final String TEMPLATE_NAME = "pet-card.ftl";
    static final int BAR_MAX_WIDTH = 156;
    private static final int MAX_NAME_DISPLAY_UNITS = 14;
    private static final int MAX_USERNAME_DISPLAY_UNITS = 22;
    private static final int MAX_BUBBLE_DISPLAY_UNITS = 42;
    private static final String SPRITE_PREFIX = "classpath:sprites/";

    private final Configuration freemarkerConfig;
    private final ResourceLoader resourceLoader;
    private final Map<String, String> spriteDataUriCache = new ConcurrentHashMap<>();

    public SvgRendererService(Configuration freemarkerConfig, ResourceLoader resourceLoader) {
        this.freemarkerConfig = Objects.requireNonNull(freemarkerConfig, "freemarkerConfig must not be null");
        this.resourceLoader = Objects.requireNonNull(resourceLoader, "resourceLoader must not be null");
    }

    public String render(PetState state) {
        return render(state, SvgTheme.DARK);
    }

    public String render(PetState state, SvgTheme theme) {
        Objects.requireNonNull(state, "state must not be null");
        SvgTheme effectiveTheme = theme != null ? theme : SvgTheme.DARK;

        Map<String, Object> model = buildTemplateModel(state, effectiveTheme);
        try {
            Template template = freemarkerConfig.getTemplate(TEMPLATE_NAME, StandardCharsets.UTF_8.name());
            StringWriter writer = new StringWriter(4096);
            template.process(model, writer);
            return writer.toString();
        } catch (IOException | TemplateException ex) {
            throw new IllegalStateException("Failed to render pet SVG template: " + TEMPLATE_NAME, ex);
        }
    }

    private Map<String, Object> buildTemplateModel(PetState state, SvgTheme theme) {
        int level = Math.max(1, state.getLevel());
        int exp = Math.max(0, state.getExp());
        int nextLevelExp = state.getNextLevelExp() > 0
                ? state.getNextLevelExp()
                : PetState.calcNextLevelExp(level);
        int hunger = clampStat(state.getHunger());
        int health = clampStat(state.getHealth());
        PetStatus status = state.getStatus() != null ? state.getStatus() : PetStatus.NORMAL;
        EvolutionForm form = state.getEvolutionForm() != null ? state.getEvolutionForm() : EvolutionForm.EGG;

        ThemePalette palette = resolvePalette(theme);
        StatusStyle statusStyle = resolveStatusStyle(status, theme);
        String spriteDataUri = resolveSpriteDataUri(form, status);

        Map<String, Object> model = new HashMap<>(48);
        model.put("isLightTheme", theme == SvgTheme.LIGHT);
        model.put("cardBgStart", palette.cardBgStart());
        model.put("cardBgEnd", palette.cardBgEnd());
        model.put("cardBorder", palette.cardBorder());
        model.put("gridDotColor", palette.gridDotColor());
        model.put("gridDotOpacity", palette.gridDotOpacity());
        model.put("stageBg", palette.stageBg());
        model.put("stageBorder", palette.stageBorder());
        model.put("stageGlowEdge", palette.stageGlowEdge());
        model.put("stageGlowOpacity", palette.stageGlowOpacity());
        model.put("shadowColor", palette.shadowColor());
        model.put("stageFooterColor", palette.stageFooterColor());
        model.put("titleColor", palette.titleColor());
        model.put("dividerColor", palette.dividerColor());
        model.put("lvBg", palette.lvBg());
        model.put("lvBorder", palette.lvBorder());
        model.put("lvText", palette.lvText());
        model.put("formBg", palette.formBg());
        model.put("formBorder", palette.formBorder());
        model.put("formText", palette.formText());
        model.put("statLabelColor", palette.statLabelColor());
        model.put("statTrackBg", palette.statTrackBg());
        model.put("statValueColor", palette.statValueColor());
        model.put("usernameColor", palette.usernameColor());
        model.put("bubbleBg", palette.bubbleBg());
        model.put("bubbleBorder", palette.bubbleBorder());
        model.put("bubbleTextColor", palette.bubbleTextColor());
        model.put("expGradStart", palette.expGradStart());
        model.put("expGradEnd", palette.expGradEnd());

        model.put("petName", truncateDisplay(defaultIfBlank(state.getName(), "Java酱"), MAX_NAME_DISPLAY_UNITS));
        model.put("username", truncateDisplay(defaultIfBlank(state.getUsername(), "coder"), MAX_USERNAME_DISPLAY_UNITS));
        model.put("level", level);
        model.put("exp", exp);
        model.put("nextLevelExp", nextLevelExp);
        model.put("hunger", hunger);
        model.put("health", health);
        model.put("barMaxWidth", BAR_MAX_WIDTH);
        model.put("hungerBarWidth", calcBarWidth(hunger, PetState.MAX_STAT));
        model.put("healthBarWidth", calcBarWidth(health, PetState.MAX_STAT));
        model.put("expBarWidth", calcBarWidth(exp, nextLevelExp));
        model.put("hungerBarColor", resolveHungerBarColor(hunger, theme));
        model.put("healthBarColor", resolveHealthBarColor(health, theme));
        model.put("statusCode", status.name());
        model.put("statusIcon", statusStyle.icon());
        model.put("statusLabel", statusStyle.label());
        model.put("accentColor", statusStyle.accentColor());
        model.put("badgeBgColor", statusStyle.badgeBgColor());
        model.put("badgeBorderColor", statusStyle.badgeBorderColor());
        model.put("animationClass", statusStyle.animationClass());
        model.put("evolutionFormCode", form.name());
        model.put("evolutionFormLabel", form.getDisplayName());
        model.put("bubbleText", truncateDisplay(
                defaultIfBlank(state.getLastBubbleText(), PetState.DEFAULT_BUBBLE_TEXT),
                MAX_BUBBLE_DISPLAY_UNITS
        ));
        model.put("spriteDataUri", spriteDataUri);
        model.put("hasSprite", !spriteDataUri.isEmpty());
        return model;
    }

    /**
     * 按优先级查找静态像素素材并转为 Base64 Data URI：
     * 1) classpath:sprites/{form}-{status}.png
     * 2) classpath:sprites/{form}.png
     * 未提供 PNG 素材时返回空字符串，由模板自动降级为内置矢量像素形象。
     */
    private String resolveSpriteDataUri(EvolutionForm form, PetStatus status) {
        String formKey = form.name().toLowerCase(Locale.ROOT);
        String statusKey = status.name().toLowerCase(Locale.ROOT);
        String cacheKey = formKey + "-" + statusKey;

        return spriteDataUriCache.computeIfAbsent(cacheKey, ignored -> {
            String specific = loadPngAsDataUri(SPRITE_PREFIX + formKey + "-" + statusKey + ".png");
            if (!specific.isEmpty()) {
                return specific;
            }
            return loadPngAsDataUri(SPRITE_PREFIX + formKey + ".png");
        });
    }

    private String loadPngAsDataUri(String location) {
        Resource resource = resourceLoader.getResource(location);
        if (!resource.exists()) {
            return "";
        }
        try (InputStream inputStream = resource.getInputStream()) {
            byte[] bytes = inputStream.readAllBytes();
            if (bytes.length == 0) {
                return "";
            }
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(bytes);
        } catch (IOException ex) {
            log.warn("Failed to load sprite asset {}, falling back to SVG pixel art", location, ex);
            return "";
        }
    }

    static int calcBarWidth(int current, int max) {
        if (current <= 0 || max <= 0) {
            return 0;
        }
        double ratio = Math.min(1.0, (double) current / (double) max);
        return Math.max(2, (int) Math.round(ratio * BAR_MAX_WIDTH));
    }

    private static String resolveHungerBarColor(int hunger, SvgTheme theme) {
        if (theme == SvgTheme.LIGHT) {
            if (hunger <= 20) {
                return "#cf222e";
            }
            if (hunger <= 50) {
                return "#bf8700";
            }
            return "#e16f24";
        }
        if (hunger <= 20) {
            return "#f85149";
        }
        if (hunger <= 50) {
            return "#d29922";
        }
        return "#f0883e";
    }

    private static String resolveHealthBarColor(int health, SvgTheme theme) {
        if (theme == SvgTheme.LIGHT) {
            if (health <= 30) {
                return "#cf222e";
            }
            if (health <= 60) {
                return "#bf8700";
            }
            return "#1a7f37";
        }
        if (health <= 30) {
            return "#f85149";
        }
        if (health <= 60) {
            return "#d29922";
        }
        return "#3fb950";
    }

    private static ThemePalette resolvePalette(SvgTheme theme) {
        if (theme == SvgTheme.LIGHT) {
            return new ThemePalette(
                    "#ffffff", "#f6f8fa", "#d0d7de",
                    "#d0d7de", "0.55",
                    "#eef3f9", "#d0d7de", "#eef3f9", "0.22",
                    "#8c959f", "#59636e",
                    "#1f2328", "#d8dee4",
                    "#ddf4ff", "#54aeff", "#0969da",
                    "#eaeef2", "#d0d7de", "#24292f",
                    "#59636e", "#eaeef2", "#24292f",
                    "#59636e",
                    "#f6f8fa", "#d0d7de", "#1f2328",
                    "#0969da", "#8250df"
            );
        }
        return new ThemePalette(
                "#0d1117", "#161b22", "#30363d",
                "#30363d", "0.45",
                "#090d13", "#21262d", "#090d13", "0.28",
                "#000000", "#8b949e",
                "#f0f6fc", "#21262d",
                "#13233a", "#1f6feb", "#79c0ff",
                "#21262d", "#30363d", "#c9d1d9",
                "#8b949e", "#21262d", "#c9d1d9",
                "#6e7681",
                "#1c2128", "#30363d", "#e6edf3",
                "#58a6ff", "#a371f7"
        );
    }

    private static StatusStyle resolveStatusStyle(PetStatus status, SvgTheme theme) {
        if (theme == SvgTheme.LIGHT) {
            return switch (status) {
                case NORMAL -> new StatusStyle("✨", "正常运转", "#0969da", "#ddf4ff", "#54aeff", "pet-float");
                case HAPPY -> new StatusStyle("🎉", "开心写码", "#1a7f37", "#dafbe1", "#4ac26b", "pet-bounce");
                case TIRED -> new StatusStyle("☕", "熬夜爆肝", "#9a6700", "#fff8c5", "#d4a72c", "pet-tired");
                case SICK -> new StatusStyle("🔥", "线上着火", "#cf222e", "#ffebe9", "#ff8182", "pet-shake");
                case HUNGRY -> new StatusStyle("🍜", "饥肠辘辘", "#bc4c00", "#fff1e5", "#f0883e", "pet-droop");
                case RUNAWAY -> new StatusStyle("🧳", "离家出走", "#59636e", "#eaeef2", "#afb8c1", "pet-fade");
            };
        }
        return switch (status) {
            case NORMAL -> new StatusStyle("✨", "正常运转", "#58a6ff", "#13233a", "#1f6feb", "pet-float");
            case HAPPY -> new StatusStyle("🎉", "开心写码", "#3fb950", "#122b1d", "#2ea043", "pet-bounce");
            case TIRED -> new StatusStyle("☕", "熬夜爆肝", "#d29922", "#2b2111", "#bb8009", "pet-tired");
            case SICK -> new StatusStyle("🔥", "线上着火", "#f85149", "#311417", "#da3633", "pet-shake");
            case HUNGRY -> new StatusStyle("🍜", "饥肠辘辘", "#f0883e", "#2f1d10", "#d18616", "pet-droop");
            case RUNAWAY -> new StatusStyle("🧳", "离家出走", "#8b949e", "#21262d", "#484f58", "pet-fade");
        };
    }

    private static int clampStat(int value) {
        return Math.max(PetState.MIN_STAT, Math.min(PetState.MAX_STAT, value));
    }

    private static String defaultIfBlank(String value, String fallback) {
        return StringUtils.hasText(value) ? value.trim() : fallback;
    }

    static String truncateDisplay(String text, int maxUnits) {
        int units = 0;
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); ) {
            int codePoint = text.codePointAt(i);
            int charWidth = Character.isIdeographic(codePoint) || codePoint > 0x2E80 ? 2 : 1;
            if (units + charWidth > maxUnits) {
                return sb + "…";
            }
            sb.appendCodePoint(codePoint);
            units += charWidth;
            i += Character.charCount(codePoint);
        }
        return text;
    }

    private record ThemePalette(
            String cardBgStart,
            String cardBgEnd,
            String cardBorder,
            String gridDotColor,
            String gridDotOpacity,
            String stageBg,
            String stageBorder,
            String stageGlowEdge,
            String stageGlowOpacity,
            String shadowColor,
            String stageFooterColor,
            String titleColor,
            String dividerColor,
            String lvBg,
            String lvBorder,
            String lvText,
            String formBg,
            String formBorder,
            String formText,
            String statLabelColor,
            String statTrackBg,
            String statValueColor,
            String usernameColor,
            String bubbleBg,
            String bubbleBorder,
            String bubbleTextColor,
            String expGradStart,
            String expGradEnd
    ) {
    }

    private record StatusStyle(
            String icon,
            String label,
            String accentColor,
            String badgeBgColor,
            String badgeBorderColor,
            String animationClass
    ) {
    }
}
