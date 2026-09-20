package com.yanxi.question.internal.service;

import java.util.Set;
import org.springframework.stereotype.Component;
import com.yanxi.taxonomy.api.TaxonomyQueryApi;

/** 选择类题型判定（answer.correctKeys ⊆ 选项 keys 校验只对这类题型生效，计划书 22 章）。 */
@Component
public class ChoiceRuleRegistry {

    private static final Set<String> CHOICE_TYPE_CODES = Set.of("SINGLE_CHOICE", "MULTI_CHOICE", "TRUE_FALSE");

    private final TaxonomyQueryApi taxonomyQueryApi;

    public ChoiceRuleRegistry(TaxonomyQueryApi taxonomyQueryApi) {
        this.taxonomyQueryApi = taxonomyQueryApi;
    }

    public boolean isChoiceType(Long questionTypeId) {
        String code = taxonomyQueryApi.questionTypeCode(questionTypeId);
        return code != null && CHOICE_TYPE_CODES.contains(code);
    }
}
