package com.yanxi.common;

/**
 * 错误码分段（计划书 36.1）：1xxx 通用 / 2xxx 题库 / 3xxx 练习 / 4xxx 批改 / 5xxx AI。
 * Phase 0 仅登记通用段；各业务段随对应 Phase 补充。
 */
public enum ErrorCode {
    /** 服务内部错误 */
    INTERNAL_ERROR(1000, "服务内部错误"),

    /** 请求参数不合法 */
    BAD_REQUEST(1100, "请求参数不合法"),

    /** 未认证 */
    UNAUTHORIZED(1200, "未认证"),

    /** 无权限 */
    FORBIDDEN(1300, "无权限"),

    /** 资源不存在 */
    NOT_FOUND(1400, "资源不存在"),

    /** 触发限流 */
    RATE_LIMITED(1500, "请求过于频繁"),

    // ---- AI（P8：未配置/未启用是正常业务态，不是系统错误） ----
    /** AI Provider 未配置（用户指令 §九） */
    AI_PROVIDER_NOT_CONFIGURED(1600, "AI 功能暂未配置"),
    /** AI 功能开关未启用 */
    AI_FEATURE_DISABLED(1601, "AI 功能未启用"),
    /** AI 用途不在白名单 */
    AI_PURPOSE_NOT_ALLOWED(1602, "未登记的 AI 用途"),
    /** AI 预算/配额用尽 */
    AI_BUDGET_EXCEEDED(1603, "AI 预算已用尽"),
    /** AI 调用失败（重试耗尽/熔断等） */
    AI_CALL_FAILED(1604, "AI 调用失败"),

    // ---- 同步（P13：冲突是业务态——LWW 落败/幂等命中均记录不覆盖） ----
    /** 同步冲突（LWW 落败或幂等命中——38.3 语义） */
    SYNC_CONFLICT(1700, "同步冲突（已记录，未覆盖）");

    private final int code;

    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    public int numeric() {
        return code;
    }

    public String defaultMessage() {
        return message;
    }
}
