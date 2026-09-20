package com.yanxi.question.internal.model;

import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

/**
 * 结构化内容块（计划书 11.2 红线：题干/选项/解析一律用内容块，禁 HTML/Markdown 大字符串）。
 * 块类型白名单由 Jackson 子类型封闭；未知 type 反序列化即失败。
 * 这是公式、图表、洗牌安全重映射、多端一致渲染的共同基础。
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
    @JsonSubTypes.Type(value = ContentBlock.TextBlock.class, name = "text"),
    @JsonSubTypes.Type(value = ContentBlock.LatexBlock.class, name = "latex"),
    @JsonSubTypes.Type(value = ContentBlock.ImageBlock.class, name = "image"),
    @JsonSubTypes.Type(value = ContentBlock.TableBlock.class, name = "table"),
    @JsonSubTypes.Type(value = ContentBlock.CodeBlock.class, name = "code"),
    @JsonSubTypes.Type(value = ContentBlock.GroupBlock.class, name = "group")
})
public sealed interface ContentBlock {

    record TextBlock(@NotBlank String text) implements ContentBlock {}

    record LatexBlock(@NotBlank String latex) implements ContentBlock {}

    record ImageBlock(@NotBlank String storageKey, Integer width, Integer height, String alt) implements ContentBlock {}

    record TableBlock(
            @NotNull @NotEmpty List<String> header, @NotNull List<List<String>> rows) implements ContentBlock {}

    record CodeBlock(String lang, @NotBlank String code) implements ContentBlock {}

    /** 分组块：嵌套子块（用于选项内部混排等）。 */
    record GroupBlock(@NotEmpty @Valid List<ContentBlock> blocks) implements ContentBlock {}
}
