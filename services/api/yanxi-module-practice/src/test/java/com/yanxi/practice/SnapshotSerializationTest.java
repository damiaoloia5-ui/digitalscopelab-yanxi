package com.yanxi.practice;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * TD-013 复现与修复验证：Jackson2 JsonNode 直接进响应 Map 时，
 * 被 Jackson3（SB4 运行时序列化器）按 JavaBean 序列化成元数据
 * （nodeType/isArray…），JSON 树本体丢失——客户端读到 stemText/options 为空。
 * 修复 = 全链路经 plain()（convertValue → 普通 Map/List/String）后再出 API。
 */
class SnapshotSerializationTest {

    private final ObjectMapper jackson2 = new ObjectMapper();

    /** Jackson3（SB4 运行时序列化器）。 */
    private final tools.jackson.databind.ObjectMapper jackson3 =
            tools.jackson.databind.json.JsonMapper.builder().build();

    @Test
    void jsonNodeDirectIsBrokenUnderJackson3() throws Exception {
        JsonNode tree = jackson2.readTree(
                "{\"stemText\":\"题干\",\"options\":[{\"key\":\"A\"}],\"contentBlocks\":[{\"type\":\"text\",\"text\":\"t\"}]}");
        String out = jackson3.writeValueAsString(tree);
        // 根因证据：输出的是 bean 属性而非 JSON 树（无 "stemText" 键）
        assertThat(out).doesNotContain("\"stemText\"");
        assertThat(out).contains("nodeType");
    }

    @Test
    void plainConversionRoundTripsEveryBlockType() throws Exception {
        String snapshotJson = jackson2.writeValueAsString(java.util.Map.of(
                "stemText", "已知 f(x) 满足条件",
                "options",
                        java.util.List.of(
                                java.util.Map.of(
                                        "key",
                                        "A",
                                        "blocks",
                                        java.util.List.of(java.util.Map.of("type", "text", "text", "选项A"))),
                                java.util.Map.of(
                                        "key",
                                        "B",
                                        "blocks",
                                        java.util.List.of(java.util.Map.of("type", "latex", "latex", "\\frac{1}{2}")))),
                "contentBlocks",
                        java.util.List.of(
                                java.util.Map.of("type", "text", "text", "文字"),
                                java.util.Map.of("type", "latex", "latex", "x^2"),
                                java.util.Map.of("type", "image", "storageKey", "k1", "alt", "图"),
                                java.util.Map.of(
                                        "type",
                                        "table",
                                        "header",
                                        java.util.List.of("x"),
                                        "rows",
                                        java.util.List.of(java.util.List.of("1"))),
                                java.util.Map.of("type", "code", "lang", "c", "code", "int x;"),
                                java.util.Map.of(
                                        "type",
                                        "group",
                                        "blocks",
                                        java.util.List.of(java.util.Map.of("type", "text", "text", "组内")))),
                "answer", java.util.Map.of("type", "choice", "correctKeys", java.util.List.of("B")),
                "explanationBlocks", java.util.List.of(java.util.Map.of("type", "text", "text", "解析"))));
        JsonNode tree = jackson2.readTree(snapshotJson);
        // 修复路径：convertValue 成普通对象后 Jackson3 正常序列化
        Object plain = jackson2.convertValue(tree, Object.class);
        String out = jackson3.writeValueAsString(plain);
        // 六类块 + options + explanation + stemText 全部以真实 JSON 形式往返
        assertThat(out).contains("\"stemText\"");
        assertThat(out).contains("\"type\":\"text\"");
        assertThat(out).contains("\"type\":\"latex\"");
        assertThat(out).contains("\"type\":\"image\"");
        assertThat(out).contains("\"type\":\"table\"");
        assertThat(out).contains("\"type\":\"code\"");
        assertThat(out).contains("\"type\":\"group\"");
        assertThat(out).contains("\"options\"");
        assertThat(out).contains("\"explanationBlocks\"");
        assertThat(out).contains("\"correctKeys\"");
        // 语义等价：再解析回来与原 JSON 树一致
        JsonNode back = jackson2.readTree(out);
        assertThat(back.get("stemText").asText()).isEqualTo("已知 f(x) 满足条件");
        assertThat(back.get("options").size()).isEqualTo(2);
        assertThat(back.get("contentBlocks").size()).isEqualTo(6);
        assertThat(back.get("answer").get("correctKeys").get(0).asText()).isEqualTo("B");
    }
}
