package com.yanxi.user;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/** 模块级测试引导：仅装配 user + infra + common（各业务模块自带测试切片）。 */
@SpringBootApplication(scanBasePackages = {"com.yanxi.user", "com.yanxi.infra", "com.yanxi.common"})
public class UserTestApplication {}
