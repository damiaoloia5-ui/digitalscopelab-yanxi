package com.yanxi.boot;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 研析 YanXi 后端入口（模块化单体聚合；计划书 29/32 章）。
 * 模块间纪律由 ModuleBoundaryArchTest 在 CI 强制。
 */
@SpringBootApplication
public class YanxiApplication {

    public static void main(String[] args) {
        SpringApplication.run(YanxiApplication.class, args);
    }
}
