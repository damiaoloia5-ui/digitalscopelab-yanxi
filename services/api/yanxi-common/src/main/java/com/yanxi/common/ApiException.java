package com.yanxi.common;

/** 业务异常：携带错误码（计划书 36.1 分段），由全局异常处理器统一转换为 Result。 */
public class ApiException extends RuntimeException {

    private final ErrorCode errorCode;

    public ApiException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
