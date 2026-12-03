package com.summary.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import javax.servlet.http.HttpServletRequest;
import javax.validation.ConstraintViolationException;

/**
 * 全局异常处理器
 *
 * <p>统一捕获并处理所有Controller层异常，返回标准JSON格式
 * <p>对应论文§5.3节：接口错误处理规范
 *
 * <h2>处理范围：</h2>
 * <ul>
 *   <li>参数校验失败 → 400 + 具体字段错误信息</li>
 *   <li>业务逻辑异常 → 500 + 业务描述</li>
 *   <li>系统运行时异常 → 500 + 通用提示</li>
 * </ul>
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * 参数绑定校验异常（@Validated/@Valid 触发）
     *
     * <p>例如：SummaryRequest中@NotBlank、@Size等注解校验失败
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<?> handleValidationException(MethodArgumentNotValidException e, HttpServletRequest request) {
        String message = e.getBindingResult().getFieldError() != null ?
                e.getBindingResult().getFieldError().getDefaultMessage() : "参数校验失败";
        log.warn("[参数校验失败] {} {} - {}", request.getMethod(), request.getRequestURI(), message);
        return Result.badRequest(message);
    }

    /**
     * 参数类型绑定异常
     */
    @ExceptionHandler(BindException.class)
    public Result<?> handleBindException(BindException e) {
        String message = e.getFieldError() != null ?
                e.getFieldError().getDefaultMessage() : "参数格式错误";
        return Result.badRequest(message);
    }

    /**
     * 约束违反异常（@RequestParam等简单参数校验）
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public Result<?> handleConstraintViolation(ConstraintViolationException e) {
        String message = e.getConstraintViolations().iterator().next().getMessage();
        return Result.badRequest(message);
    }

    /** 未登录 → HTTP 401 */
    @ExceptionHandler(AuthContext.UnauthorizedException.class)
    public org.springframework.http.ResponseEntity<Result<?>> handleUnauthorized(AuthContext.UnauthorizedException e) {
        return org.springframework.http.ResponseEntity.status(401).body(Result.unauthorized(e.getMessage()));
    }

    /** 参数不合法（Service 校验） → 400 */
    @ExceptionHandler(IllegalArgumentException.class)
    public Result<?> handleIllegalArgument(IllegalArgumentException e) {
        return Result.badRequest(e.getMessage());
    }

    /** 记录不存在或不属于当前用户 → 404（不区分两者，避免泄露他人记录是否存在） */
    @ExceptionHandler(NotFoundException.class)
    public Result<?> handleNotFound(NotFoundException e) {
        return Result.notFound(e.getMessage());
    }

    /** 算法服务失败 → 502，前端据此提示「算法服务异常」，不再静默降级 */
    @ExceptionHandler(com.summary.algorithm.AlgorithmException.class)
    public Result<?> handleAlgorithm(com.summary.algorithm.AlgorithmException e, HttpServletRequest request) {
        log.error("[算法异常] {} {} - {}", request.getMethod(), request.getRequestURI(), e.getMessage());
        return Result.error(502, "摘要算法执行失败：" + e.getMessage());
    }

    /**
     * 业务运行时异常（Service层主动抛出）
     *
     * <p>例如：用户不存在、密码错误、记录未找到等
     */
    @ExceptionHandler(RuntimeException.class)
    public Result<?> handleRuntimeException(RuntimeException e, HttpServletRequest request) {
        log.error("[业务异常] {} {} - {}", request.getMethod(), request.getRequestURI(), e.getMessage());
        return Result.error(e.getMessage());
    }

    /**
     * 全局兜底异常处理
     */
    @ExceptionHandler(Exception.class)
    public Result<?> handleException(Exception e, HttpServletRequest request) {
        log.error("[系统异常] {} {} - {}", request.getMethod(), request.getRequestURI(), e.getMessage(), e);
        return Result.error("系统繁忙，请稍后重试");
    }
}
