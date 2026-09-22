package com.yanxi.question;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/** 模块级测试引导：question 依赖 taxonomy（经其 api 包）。 */
@SpringBootApplication(
        scanBasePackages = {
            "com.yanxi.question",
            "com.yanxi.taxonomy",
            "com.yanxi.aibridge",
            "com.yanxi.infra",
            "com.yanxi.common"
        })
public class QuestionTestApplication {}
