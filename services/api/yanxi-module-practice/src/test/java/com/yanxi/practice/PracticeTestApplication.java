package com.yanxi.practice;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/** 模块级测试引导：practice → question（→ aibridge）→ taxonomy + grading + infra。 */
@SpringBootApplication(
        scanBasePackages = {
            "com.yanxi.practice",
            "com.yanxi.grading",
            "com.yanxi.question",
            "com.yanxi.aibridge",
            "com.yanxi.taxonomy",
            "com.yanxi.infra",
            "com.yanxi.common"
        })
public class PracticeTestApplication {}
