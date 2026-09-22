package com.yanxi.grading.internal.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;

/**
 * 填空 L1 规范化匹配器（计划书 22.7）：
 * 全半角/大小写(英文)/首尾空白/连续空格/中文数字↔阿拉伯数字/常用单位同义(数值型)/千分位逗号/百分号归一
 * → 精确匹配 或 数值解析后相等（容差 1e-9）。
 * 纯函数——金集单测覆盖每条规则。
 */
public final class BlankNormalizer {

    private static final double EPSILON = 1e-9;

    private static final Map<String, String> CN_DIGITS = Map.ofEntries(
            Map.entry("零", "0"),
            Map.entry("一", "1"),
            Map.entry("二", "2"),
            Map.entry("三", "3"),
            Map.entry("四", "4"),
            Map.entry("五", "5"),
            Map.entry("六", "6"),
            Map.entry("七", "7"),
            Map.entry("八", "8"),
            Map.entry("九", "9"),
            Map.entry("十", "10"),
            Map.entry("廿", "20"),
            Map.entry("百", "100"));

    private BlankNormalizer() {}

    /** L1 判定：规范化后相等，或双方可数值化且差 < 1e-9。 */
    public static boolean matches(String expected, String user) {
        if (expected == null || user == null) {
            return false;
        }
        String a = normalize(expected);
        String b = normalize(user);
        if (a.equals(b)) {
            return true;
        }
        BigDecimal na = parseNumeric(a);
        BigDecimal nb = parseNumeric(b);
        if (na != null && nb != null) {
            return na.subtract(nb).abs().compareTo(BigDecimal.valueOf(EPSILON)) < 0;
        }
        return false;
    }

    /** L1 规范化（也是 L2 别名表的 normalized_form 生成器）。 */
    public static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.strip();
        // 全角 → 半角
        StringBuilder sb = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            if (c >= 0xFF01 && c <= 0xFF5E) {
                sb.append((char) (c - 0xFEE0));
            } else if (c == 0x3000) {
                sb.append(' ');
            } else {
                sb.append(c);
            }
        }
        s = sb.toString();
        // 英文小写 + 连续空白折叠
        s = s.toLowerCase().replaceAll("\\s+", " ");
        // 千分位逗号（1,234 → 1234；仅数字上下文）
        s = s.replaceAll("(?<=\\d),(?=\\d\\d\\d(?!\\d))", "");
        // 百分号归一（50% → 0.5 语义由数值比较处理；这里统一符号形态）
        s = s.replace("％", "%");
        // 中文数字（整体为中文数字时转换，避免"第2题"类文本误转）
        String converted = tryConvertChineseNumber(s);
        if (converted != null) {
            s = converted;
        }
        // 单位同义（仅数值型：末尾单位互换后数值比较）
        s = normalizeUnits(s);
        return s;
    }

    private static String tryConvertChineseNumber(String s) {
        String compact = s.replace(" ", "");
        if (compact.isEmpty()) {
            return null;
        }
        // 组合式：X十Y（十二=12、二十三=23、十五=15）
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^([一二三四五六七八九]?)(十)([一二三四五六七八九]?)$")
                .matcher(compact);
        if (m.matches()) {
            String tensPart = m.group(1);
            String onesPart = m.group(3);
            int tens = tensPart == null || tensPart.isEmpty() ? 1 : Integer.parseInt(CN_DIGITS.get(tensPart));
            int ones = onesPart == null || onesPart.isEmpty() ? 0 : Integer.parseInt(CN_DIGITS.get(onesPart));
            return String.valueOf(tens * 10 + ones);
        }
        if (!compact.chars().allMatch(c -> CN_DIGITS.containsKey(String.valueOf((char) c)))) {
            return null;
        }
        StringBuilder out = new StringBuilder();
        for (char c : compact.toCharArray()) {
            out.append(CN_DIGITS.get(String.valueOf(c)));
        }
        return out.toString();
    }

    private static String normalizeUnits(String s) {
        // 数值 + 单位：米↔m、厘米↔cm、千克/kg、公里/km——统一为英文单位便于比较
        return s.replaceAll("(?<=\\d)\\s*米$", "m")
                .replaceAll("(?<=\\d)\\s*厘米$", "cm")
                .replaceAll("(?<=\\d)\\s*千克$", "kg")
                .replaceAll("(?<=\\d)\\s*公斤$", "kg")
                .replaceAll("(?<=\\d)\\s*公里$", "km")
                .replaceAll("(?<=\\d)\\s*千米$", "km");
    }

    /** 数值解析：支持小数/负号/百分号（50% → 0.5）/简单分数（3/4 → 0.75）。 */
    static BigDecimal parseNumeric(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        String t = s.replace(" ", "");
        boolean percent = t.endsWith("%");
        if (percent) {
            t = t.substring(0, t.length() - 1);
        }
        BigDecimal value = null;
        try {
            value = new BigDecimal(t);
        } catch (NumberFormatException e) {
            BigDecimal frac = parseFraction(t);
            if (frac == null) {
                return null;
            }
            value = frac;
        }
        if (percent) {
            value = value.divide(BigDecimal.valueOf(100), 10, RoundingMode.HALF_UP);
        }
        return value;
    }

    private static BigDecimal parseFraction(String t) {
        int slash = t.indexOf('/');
        if (slash <= 0 || slash != t.lastIndexOf('/')) {
            return null;
        }
        try {
            BigDecimal num = new BigDecimal(t.substring(0, slash));
            BigDecimal den = new BigDecimal(t.substring(slash + 1));
            if (den.signum() == 0) {
                return null;
            }
            return num.divide(den, 10, RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
