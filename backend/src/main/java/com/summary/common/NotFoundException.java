package com.summary.common;

/** 资源不存在，或不属于当前用户 */
public class NotFoundException extends RuntimeException {
    public NotFoundException(String message) { super(message); }
}
