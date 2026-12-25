package com.summary.algorithm;

/** 摘要算法执行失败（Python 不可用、超时、输出非法或返回 error） */
public class AlgorithmException extends RuntimeException {
    public AlgorithmException(String message) { super(message); }
    public AlgorithmException(String message, Throwable cause) { super(message, cause); }
}
