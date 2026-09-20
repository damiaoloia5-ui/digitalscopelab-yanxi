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
    RATE_LIMITED(1500, "请求过于频繁");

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
