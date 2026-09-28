package com.yanxi.admin;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/** 模块级测试引导：admin 只需 op_* 表族（其余服务不装配——权限矩阵聚焦）。 */
@SpringBootApplication(scanBasePackages = {"com.yanxi.admin", "com.yanxi.infra", "com.yanxi.common"})
public class AdminTestApplication {}
