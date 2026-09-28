package com.yanxi.infra.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.ser.std.ToStringSerializer;

/**
 * 全局 Long → String 序列化（UI 检验实测发现的 P1 精度缺陷修复）：
 * 雪花 ID（~2.1e18）超出 JS Number.MAX_SAFE_INTEGER（~9.0e15），
 * 前端 JSON.parse 丢精度 → 继续链接指向不存在的会话 / 作答发错 instanceId。
 * 所有 BIGINT ID 以字符串下发；数值统计（分数/计数/时长）不受影响。
 */
@Configuration
public class JacksonLongAsStringConfig {

    @Bean
    public SimpleModule longAsStringModule() {
        SimpleModule module = new SimpleModule("yanxi-long-as-string");
        module.addSerializer(Long.class, ToStringSerializer.instance);
        module.addSerializer(Long.TYPE, ToStringSerializer.instance);
        return module;
    }
}
