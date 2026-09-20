package com.yanxi.common;

/**
 * 统一响应封装（计划书 36.1：{code, message, data}）。
 * Phase 0 仅定义结构；业务端点自 Phase 1 起使用。
 *
 * @param code
 *            0 表示成功，其余为错误码
 * @param message
 *            人类可读信息
 * @param data
 *            业务数据
 */
public record Result<T>(int code, String message, T data) {

    public static <T> Result<T> ok(T data) {
        return new Result<>(0, "ok", data);
    }

    public static <T> Result<T> ok() {
        return ok(null);
    }

    public static <T> Result<T> error(ErrorCode errorCode) {
        return new Result<>(errorCode.numeric(), errorCode.defaultMessage(), null);
    }

    public static <T> Result<T> error(ErrorCode errorCode, String message) {
        return new Result<>(errorCode.numeric(), message, null);
    }
}
