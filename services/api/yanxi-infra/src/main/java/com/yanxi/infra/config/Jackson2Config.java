package com.yanxi.infra.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Jackson 2 ObjectMapper（模块内部使用：MP TypeHandler / 内容块序列化 / JWT 过滤器错误输出）。
 * Spring Boot 4 默认 Web 层为 Jackson 3（tools.jackson），Jackson 2 bean 需自备。
 */
@Configuration
public class Jackson2Config {

    @Bean
    public ObjectMapper jackson2ObjectMapper() {
        return new ObjectMapper();
    }
}
