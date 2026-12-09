package com.fengwanli.seckillticket.common;

/**
 * 业务异常。抛出后由 GlobalExceptionHandler 统一转成 Result。
 * code 约定：1xxx 通用，2xxx 票务，3xxx 订单
 */
public class BizException extends RuntimeException {

    private final int code;

    public BizException(int code, String message) {
        super(message);
        this.code = code;
    }

    public BizException(String message) {
        this(1000, message);
    }

    public int getCode() {
        return code;
    }
}