package com.yanxi.ingest;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/** 模块级测试引导：ingest → question → taxonomy（经 api 包）+ infra。 */
@SpringBootApplication(
        scanBasePackages = {
            "com.yanxi.ingest",
            "com.yanxi.question",
            "com.yanxi.taxonomy",
            "com.yanxi.infra",
            "com.yanxi.common"
        })
public class IngestTestApplication {}
