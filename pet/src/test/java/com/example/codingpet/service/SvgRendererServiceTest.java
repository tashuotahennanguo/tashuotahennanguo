package com.example.codingpet.service;

import com.example.codingpet.domain.EvolutionForm;
import com.example.codingpet.domain.PetState;
import com.example.codingpet.domain.PetStatus;
import com.example.codingpet.domain.SvgTheme;
import freemarker.template.Configuration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SvgRendererServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-12T12:00:00Z");

    private Configuration freemarkerConfig;
    private SvgRendererService rendererService;

    @BeforeEach
    void setUp() {
        freemarkerConfig = new Configuration(Configuration.VERSION_2_3_33);
        freemarkerConfig.setClassLoaderForTemplateLoading(getClass().getClassLoader(), "templates");
        freemarkerConfig.setDefaultEncoding(StandardCharsets.UTF_8.name());
        rendererService = new SvgRendererService(freemarkerConfig, new DefaultResourceLoader());
    }

    @Test
    @DisplayName("全部 4 种进化形态与 6 种状态组合在深浅双主题下均可渲染出合法 420x160 SVG XML 且不含 script 标签")
    void render_whenAllFormAndStatusCombinations_producesValidSvgWithoutScript() throws Exception {
        for (SvgTheme theme : SvgTheme.values()) {
            for (EvolutionForm form : EvolutionForm.values()) {
                for (PetStatus status : PetStatus.values()) {
                    PetState state = PetState.createDefault("octocat", "Java酱", FIXED_NOW);
                    state.setLevel(form == EvolutionForm.EGG ? 3 : 12);
                    state.setExp(60);
                    state.setNextLevelExp(state.getLevel() * 100);
                    state.setHunger(status == PetStatus.RUNAWAY ? 0 : 75);
                    state.setHealth(status == PetStatus.SICK ? 40 : 95);
                    state.setStatus(status);
                    state.setEvolutionForm(form);

                    String svg = rendererService.render(state, theme);
                    Document doc = parseXml(svg);
                    Element root = doc.getDocumentElement();

                    assertThat(root.getTagName()).isEqualTo("svg");
                    assertThat(root.getAttribute("width")).isEqualTo("420");
                    assertThat(root.getAttribute("height")).isEqualTo("160");
                    assertThat(root.getAttribute("viewBox")).isEqualTo("0 0 420 160");
                    assertThat(doc.getElementsByTagName("script").getLength()).isZero();
                    assertThat(svg).contains("@keyframes");
                    assertThat(svg).contains(form.getDisplayName());
                    if (theme == SvgTheme.LIGHT) {
                        assertThat(svg).contains("#ffffff").contains("#f6f8fa");
                    } else {
                        assertThat(svg).contains("#0d1117").contains("#161b22");
                    }
                }
            }
        }
    }

    @Test
    @DisplayName("渲染结果准确反映宠物名称、等级、进度数值、状态徽章与气泡文案")
    void render_whenTiredAndSickStates_rendersExpectedBadgesAndBubbleTexts() throws Exception {
        PetState tiredState = PetState.createDefault("dev-user", "Java酱", FIXED_NOW);
        tiredState.setLevel(5);
        tiredState.setExp(250);
        tiredState.setNextLevelExp(500);
        tiredState.setHunger(50);
        tiredState.setHealth(90);
        tiredState.setStatus(PetStatus.TIRED);
        tiredState.setLastBubbleText("凌晨还在写代码，注意头发！");

        String tiredSvg = rendererService.render(tiredState);
        parseXml(tiredSvg);
        assertThat(tiredSvg)
                .contains("Java酱")
                .contains("Lv.5")
                .contains("50/100")
                .contains("90/100")
                .contains("250/500")
                .contains("☕ 熬夜爆肝")
                .contains("凌晨还在写代码，注意头发！")
                .contains("pet-tired");

        PetState sickState = PetState.createDefault("dev-user", "Java酱", FIXED_NOW);
        sickState.setStatus(PetStatus.SICK);
        sickState.setHunger(0);
        sickState.setHealth(0);
        sickState.setExp(0);
        sickState.setLastBubbleText("构建红了！快救火！");

        String sickSvg = rendererService.render(sickState);
        parseXml(sickSvg);
        assertThat(sickSvg)
                .contains("🔥 线上着火")
                .contains("构建红了！快救火！")
                .contains("0/100")
                .contains("pet-shake");
    }

    @Test
    @DisplayName("名称与气泡包含 XML 特殊字符或 script 注入时自动转义且保持合法 XML")
    void render_whenSpecialXmlOrScriptInText_escapesSafelyAndRemainsWellFormedXml() throws Exception {
        PetState state = PetState.createDefault("a&b<c>", "<script>alert(1)</script>", FIXED_NOW);
        state.setLastBubbleText("修复 <tag> & \"quotes\" 'ok'");

        String svg = rendererService.render(state);
        Document doc = parseXml(svg);

        assertThat(doc.getElementsByTagName("script").getLength()).isZero();
        assertThat(svg).contains("&lt;tag&gt; &amp;");
        assertThat(svg).contains("&lt;script&gt;");
    }

    @Test
    @DisplayName("存在静态 PNG 素材时按 {form}-{status}.png 优先于 {form}.png 加载为 Base64 Data URI")
    void render_whenSpriteAssetsExist_embedsBase64ImageWithStatusPriority() throws Exception {
        byte[] specificBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x01, 0x02};
        byte[] genericBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x09, 0x09};
        Map<String, byte[]> fakeSprites = Map.of(
                "classpath:sprites/coffee_knight-sick.png", specificBytes,
                "classpath:sprites/coffee_knight.png", genericBytes
        );

        ResourceLoader stubLoader = new DefaultResourceLoader() {
            @Override
            public Resource getResource(String location) {
                if (fakeSprites.containsKey(location)) {
                    return new ByteArrayResource(fakeSprites.get(location));
                }
                return super.getResource(location);
            }
        };
        SvgRendererService serviceWithSprites = new SvgRendererService(freemarkerConfig, stubLoader);

        PetState sickKnight = PetState.createDefault("dev", "Java酱", FIXED_NOW);
        sickKnight.setEvolutionForm(EvolutionForm.COFFEE_KNIGHT);
        sickKnight.setStatus(PetStatus.SICK);
        String sickSvg = serviceWithSprites.render(sickKnight);
        parseXml(sickSvg);
        assertThat(sickSvg).contains("data:image/png;base64," + Base64.getEncoder().encodeToString(specificBytes));

        PetState normalKnight = PetState.createDefault("dev", "Java酱", FIXED_NOW);
        normalKnight.setEvolutionForm(EvolutionForm.COFFEE_KNIGHT);
        normalKnight.setStatus(PetStatus.NORMAL);
        String normalSvg = serviceWithSprites.render(normalKnight);
        parseXml(normalSvg);
        assertThat(normalSvg).contains("data:image/png;base64," + Base64.getEncoder().encodeToString(genericBytes));
    }

    @Test
    @DisplayName("进度条宽度计算与超长文案截断满足边界约束")
    void calcBarWidthAndTruncate_respectsBoundaries() {
        assertThat(SvgRendererService.calcBarWidth(0, 100)).isZero();
        assertThat(SvgRendererService.calcBarWidth(-5, 100)).isZero();
        assertThat(SvgRendererService.calcBarWidth(1, 1000)).isEqualTo(2);
        assertThat(SvgRendererService.calcBarWidth(50, 100)).isEqualTo(78);
        assertThat(SvgRendererService.calcBarWidth(150, 100)).isEqualTo(SvgRendererService.BAR_MAX_WIDTH);

        String builtinLongBubble = "太久没写代码，我去别人家找饭吃了";
        assertThat(SvgRendererService.truncateDisplay(builtinLongBubble, 42)).isEqualTo(builtinLongBubble);

        String overlyLong = "这是一段非常非常非常非常非常非常非常非常非常长的自定义吐槽气泡文案";
        assertThat(SvgRendererService.truncateDisplay(overlyLong, 42)).endsWith("…");
    }

    @Test
    @DisplayName("传入 null 状态时抛出 NullPointerException")
    void render_whenStateNull_throwsNullPointerException() {
        assertThatThrownBy(() -> rendererService.render(null))
                .isInstanceOf(NullPointerException.class);
    }

    private static Document parseXml(String svg) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        return factory.newDocumentBuilder().parse(new InputSource(new StringReader(svg)));
    }
}
