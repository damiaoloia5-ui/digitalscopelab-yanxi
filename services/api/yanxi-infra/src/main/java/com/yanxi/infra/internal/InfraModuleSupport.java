package com.yanxi.infra.internal;

/**
 * Infra 模块内部支撑类：Phase 0 仅占位，用于建立包结构并作为 ArchUnit
 * 模块边界规则（yanxi-boot ModuleBoundaryArchTest）的作用对象。
 * internal 包禁止其他模块访问。
 */
public final class InfraModuleSupport {

    private InfraModuleSupport() {
    }
}
