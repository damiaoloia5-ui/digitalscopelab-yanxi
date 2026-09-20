package com.yanxi.boot;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 研析 YanXi 后端入口（模块化单体聚合；计划书 29/32 章）。
 * 启动类位于 com.yanxi.boot，必须显式扫描整个 com.yanxi（各模块 Bean 才会装配）。
 */
@SpringBootApplication(scanBasePackages = "com.yanxi")
public class YanxiApplication {

    public static void main(String[] args) {
        SpringApplication.run(YanxiApplication.class, args);
    }
}
