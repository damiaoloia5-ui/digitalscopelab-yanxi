package com.yanxi.practice.internal.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 选项洗牌安全判定（指令 §9 / 计划书 19.2）：
 * SAFE / CONDITIONALLY_SAFE / FORBIDDEN 三级。
 * 四层防线的第 1 层（录入检查）与第 3 层（Runtime 再判）共用本分类器。
 * 红线：无法证明安全 = FORBIDDEN（默认保守）。
 */
public final class ShuffleSafety {

    public enum Level {
        SAFE,
        CONDITIONALLY_SAFE,
        FORBIDDEN
    }

    public record Verdict(Level level, List<String> reasons) {}

    /** 题干/选项中的危险模式（19.2 判定清单 1-5 + 指令 §9 补充）。 */
    private static final List<Pattern> DANGER_PATTERNS = List.of(
            // 指代其他选项
            Pattern.compile("以上(都|均|全部)?(正确|对|错误|不对|不正确)"),
            Pattern.compile("上述?(①|②|③|④|1|2|3|4)?(都|均|全部)?(正确|错误)"),
            Pattern.compile("[ABCD][、,，和与及]\\s*[ABCD].{0,6}(均|都|正确)"),
            Pattern.compile("只有\\s*[ABCD]\\s*(和|与|、)\\s*[ABCD]"),
            Pattern.compile("[ABCD]\\s*(和|与)\\s*[ABCD]"),
            // 顺序/位置语义
            Pattern.compile("按(照)?(选项|从大到小|从小到大|先后|顺序)"),
            Pattern.compile("(从大到小|从小到大|由大到小|由小到大)(排列|排序|顺序)"),
            Pattern.compile("(前两|后两|最前|最后)(项|个|条)"),
            Pattern.compile("第\\s*[一二三四nN]?\\s*(个|项|步)"),
            // 选项编号语义
            Pattern.compile("排列(顺序|如下)"),
            Pattern.compile("(依次|分别)对应"),
            Pattern.compile("(A|B|C|D)\\s*(所示|所述|中的)"));

    /** 解析中的裸字母引用（19.2 规则 6：无法结构化重映射 → FORBIDDEN）。 */
    private static final Pattern BARE_LETTER_REF =
            Pattern.compile("(选项|答案|选)\\s*[为是：:]?\\s*[「\\\"']?[ABCD][」\\\"']?|正确答案.{0,3}[ABCD]");

    private ShuffleSafety() {}

    /**
     * 判定一道题能否安全洗牌。
     *
     * @param stemBlocks     题干文本块（拼接检测）
     * @param optionTexts    各选项文本
     * @param explanationText 解析纯文本（检测裸字母引用）
     * @param manualAllowed  人工确认的 option_shuffle_allowed（false → 直接 FORBIDDEN）
     */
    public static Verdict classify(
            String stemText, List<String> optionTexts, String explanationText, boolean manualAllowed) {
        List<String> reasons = new ArrayList<>();
        if (!manualAllowed) {
            reasons.add("未获人工洗牌确认（option_shuffle_allowed=false）");
            return new Verdict(Level.FORBIDDEN, reasons);
        }
        scan(stemText, "题干", reasons);
        for (int i = 0; i < optionTexts.size(); i++) {
            scan(optionTexts.get(i), "选项" + (i + 1), reasons);
        }
        if (explanationText != null && !explanationText.isBlank()) {
            var m = BARE_LETTER_REF.matcher(explanationText);
            if (m.find()) {
                reasons.add("解析存在裸字母引用（" + m.group().trim() + "）——无法结构化重映射");
            }
        }
        if (!reasons.isEmpty()) {
            return new Verdict(Level.FORBIDDEN, reasons);
        }
        // 通过全部危险模式 → SAFE（选项数 < 2 无意义）
        return optionTexts.size() < 2
                ? new Verdict(Level.FORBIDDEN, List.of("选项数不足 2"))
                : new Verdict(Level.SAFE, List.of());
    }

    private static void scan(String text, String where, List<String> reasons) {
        if (text == null || text.isBlank()) {
            return;
        }
        for (Pattern p : DANGER_PATTERNS) {
            var m = p.matcher(text);
            if (m.find()) {
                reasons.add(where + " 命中危险模式「" + m.group().trim() + "」");
            }
        }
    }

    /**
     * Runtime 生成置换（四层防线第 3 层）：
     * 分类器判定 + shuffle_rule 覆盖（FORBIDDEN 尊重；GROUP 暂按保守 FORBIDDEN 处理——P5 不做分组洗牌）。
     * 返回 null = 不洗（保持原序）。
     */
    public static List<String> buildPermutation(
            Long instanceSeed,
            List<String> originalKeys,
            String stemText,
            List<String> optionTexts,
            String explanationText,
            boolean manualAllowed,
            Map<String, Object> shuffleRule) {
        if (shuffleRule != null && "FORBIDDEN".equals(String.valueOf(shuffleRule.get("mode")))) {
            return null;
        }
        Verdict v = classify(stemText, optionTexts, explanationText, manualAllowed);
        if (v.level() != Level.SAFE || originalKeys == null || originalKeys.size() < 2) {
            return null;
        }
        java.util.Collections.shuffle(originalKeys, new java.util.Random(instanceSeed));
        return originalKeys;
    }
}
