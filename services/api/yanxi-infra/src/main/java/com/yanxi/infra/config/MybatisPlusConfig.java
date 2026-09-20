package com.yanxi.infra.config;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;

/**
 * MyBatis-Plus 全局配置（计划书 30/32 章）。
 * Mapper 统一置于各模块 internal.mapper 包：字符串扫描不构成编译期跨模块依赖
 * （ArchUnit 只约束类依赖；模块间调用仍必须走对方 api 包）。
 */
@Configuration
@MapperScan("com.yanxi.**.internal.mapper")
public class MybatisPlusConfig {

    /** 分页插件（列表接口均走 selectPage，防全表扫描）。 */
    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));
        return interceptor;
    }
}
