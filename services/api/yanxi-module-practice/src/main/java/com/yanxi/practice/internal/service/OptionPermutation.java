package com.yanxi.practice.internal.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 选项置换映射（指令 §7-8）：display ↔ original 双向映射 + 解析 Option Ref 重排。
 * 置换语义：permutation[i] = 第 i 个显示位放哪个原始 key。
 * 用户提交 display key → mapAnswerToOriginal 映射回原始 key → 进入 Grading。
 */
public final class OptionPermutation {

    private OptionPermutation() {}

    /** 解析 permutation JSON（{"display":["C","A","D","B"]}）为有序映射。 */
    public static List<String> parse(String permutationJson) {
        if (permutationJson == null || permutationJson.isBlank() || "null".equals(permutationJson)) {
            return null;
        }
        String s = permutationJson.replace("\"", "").replace("{", "").replace("}", "");
        int i = s.indexOf('[');
        int j = s.indexOf(']');
        if (i < 0 || j < 0 || j <= i) {
            return null;
        }
        List<String> keys = new ArrayList<>();
        for (String part : s.substring(i + 1, j).split(",")) {
            String k = part.trim();
            if (!k.isEmpty()) {
                keys.add(k);
            }
        }
        return keys.size() < 2 ? null : keys;
    }

    /** display 位（1-based）→ 原始 key。 */
    public static String originalAt(List<String> permutation, int displayPosition) {
        if (permutation == null) {
            return null;
        }
        int idx = displayPosition - 1;
        return idx >= 0 && idx < permutation.size() ? permutation.get(idx) : null;
    }

    /** 原始 key → 当前显示位（1-based）；无置换时恒等。 */
    public static int displayPositionOf(List<String> permutation, String originalKey) {
        if (permutation == null) {
            return originalKey.charAt(0) - 'A' + 1;
        }
        int idx = permutation.indexOf(originalKey);
        return idx >= 0 ? idx + 1 : originalKey.charAt(0) - 'A' + 1;
    }

    /** 原始 key → 当前显示字母（A 起始）；无置换时恒等。 */
    public static String displayLabelOf(List<String> permutation, String originalKey) {
        int pos = displayPositionOf(permutation, originalKey);
        return String.valueOf((char) ('A' + pos - 1));
    }

    /** 用户答案（display 字母）→ 原始 key；无置换时恒等（P3 选择题提交即原始 key 形态的防御层）。 */
    public static Object mapAnswerToOriginal(List<String> permutation, Object userAnswer) {
        if (permutation == null || userAnswer == null) {
            return userAnswer;
        }
        if (userAnswer instanceof String s) {
            int pos = s.trim().toUpperCase().charAt(0) - 'A' + 1;
            String orig = originalAt(permutation, pos);
            return orig != null ? orig : s;
        }
        if (userAnswer instanceof List<?> list) {
            List<Object> out = new ArrayList<>();
            for (Object o : list) {
                out.add(mapAnswerToOriginal(permutation, o));
            }
            return out;
        }
        return userAnswer;
    }

    /**
     * 解析结构化 OPTION Ref 重排（指令 §8）：
     * 解析块中的 {"ref":"OPTION","key":"C"} → 客户端渲染时应显示当前显示字母。
     * 服务端把每个块的 ref key 替换为 displayLabel，前端无需理解置换。
     */
    public static List<Map<String, Object>> remapExplanationRefs(
            List<Map<String, Object>> explanationBlocks, List<String> permutation) {
        if (permutation == null || explanationBlocks == null) {
            return explanationBlocks;
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> block : explanationBlocks) {
            Map<String, Object> copy = new LinkedHashMap<>(block);
            if ("OPTION_REF".equals(block.get("ref")) && block.get("key") != null) {
                copy.put("displayLabel", displayLabelOf(permutation, String.valueOf(block.get("key"))));
            }
            out.add(copy);
        }
        return out;
    }

    /** 生成可存库的 permutation JSON（保持与 parse 对称的紧凑形态）。 */
    public static String toJson(List<String> permutation) {
        if (permutation == null) {
            return null;
        }
        StringBuilder sb = new StringBuilder("{\"display\":[");
        for (int i = 0; i < permutation.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append('"').append(permutation.get(i)).append('"');
        }
        return sb.append("]}").toString();
    }
}
