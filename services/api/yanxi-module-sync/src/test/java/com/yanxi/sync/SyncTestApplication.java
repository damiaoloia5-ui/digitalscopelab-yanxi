package com.yanxi.sync;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/** 模块级测试引导：sync（独立域——只依赖 common/infra）。 */
@SpringBootApplication(scanBasePackages = {"com.yanxi.sync", "com.yanxi.infra", "com.yanxi.common"})
public class SyncTestApplication {}
