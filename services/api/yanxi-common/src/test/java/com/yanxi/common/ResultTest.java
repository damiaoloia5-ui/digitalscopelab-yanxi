package com.yanxi.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ResultTest {

    @Test
    void okShouldWrapDataWithZeroCode() {
        Result<String> result = Result.ok("data");

        assertThat(result.code()).isZero();
        assertThat(result.message()).isEqualTo("ok");
        assertThat(result.data()).isEqualTo("data");
    }

    @Test
    void okWithoutDataShouldReturnNullData() {
        Result<Void> result = Result.ok();

        assertThat(result.data()).isNull();
    }

    @Test
    void errorShouldCarryErrorCodeAndMessage() {
        Result<Void> result = Result.error(ErrorCode.NOT_FOUND);

        assertThat(result.code()).isEqualTo(1400);
        assertThat(result.message()).isEqualTo("资源不存在");
        assertThat(result.data()).isNull();
    }
}
