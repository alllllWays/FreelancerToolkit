package com.freelancer.toolkit.common.exception;

import com.freelancer.toolkit.common.response.ApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.List;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusinessException(BusinessException ex) {
        log.warn("Business exception: code={}, message={}", ex.getCode(), ex.getMessage());
        ApiResponse<Void> response;
        if (ex.getFieldErrors() != null) {
            response = ApiResponse.error(ex.getCode(), ex.getMessage(), ex.getFieldErrors());
        } else {
            response = ApiResponse.error(ex.getCode(), ex.getMessage());
        }
        return ResponseEntity.status(HttpStatus.valueOf(ex.getCode())).body(response);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidationException(MethodArgumentNotValidException ex) {
        List<ApiResponse.FieldError> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> ApiResponse.FieldError.builder()
                        .field(fe.getField())
                        .message(fe.getDefaultMessage())
                        .build())
                .toList();
        ApiResponse<Void> response = ApiResponse.error(400, "Invalid request parameters", fieldErrors);
        return ResponseEntity.badRequest().body(response);
    }

    /**
     * 请求体不可读：JSON 语法错误、字段类型不匹配（如枚举取到非法值、budget 传非数字、
     * start_time 传非时间格式）、或缺少必需的请求体。
     * 一律 400，不落入兜底 500。
     *
     * 安全：异常 message 可能包含请求体片段，而登录/注册请求体含密码，
     * 因此这里只记录异常类名，不记录 message，避免密码进入日志（PRD 日志约束）。
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleUnreadableBody(HttpMessageNotReadableException ex) {
        log.warn("Malformed request body: {}", ex.getClass().getSimpleName());
        return ResponseEntity.badRequest()
                .body(ApiResponse.error(400, "请求体格式不正确，无法解析"));
    }

    /**
     * 路径变量/查询参数类型不匹配：如 {id} 传入非法 UUID、page 传入非数字。
     * 只记录参数名，不记录原始取值。
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        log.warn("Argument type mismatch: name={}, requiredType={}",
                ex.getName(),
                ex.getRequiredType() != null ? ex.getRequiredType().getSimpleName() : "unknown");
        return ResponseEntity.badRequest()
                .body(ApiResponse.error(400, "请求参数类型不正确: " + ex.getName()));
    }

    /** 缺少必填的请求参数。 */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResponse<Void>> handleMissingParam(MissingServletRequestParameterException ex) {
        log.warn("Missing request parameter: {}", ex.getParameterName());
        return ResponseEntity.badRequest()
                .body(ApiResponse.error(400, "缺少必填请求参数: " + ex.getParameterName()));
    }

    /** 方法级参数校验失败（@RequestParam / @PathVariable 上的约束注解）。 */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiResponse<Void>> handleHandlerMethodValidation(HandlerMethodValidationException ex) {
        List<ApiResponse.FieldError> fieldErrors = ex.getAllErrors().stream()
                .map(GlobalExceptionHandler::toFieldError)
                .toList();
        log.warn("Handler method validation failed: {} violation(s)", fieldErrors.size());
        return ResponseEntity.badRequest()
                .body(ApiResponse.error(400, "Invalid request parameters", fieldErrors));
    }

    /**
     * 从 MessageSourceResolvable 提取字段名与错误信息。
     * FieldError 子类直接用 getField()；其余情况退回 codes 的最后一段（即参数名）。
     */
    private static ApiResponse.FieldError toFieldError(MessageSourceResolvable resolvable) {
        String field;
        if (resolvable instanceof org.springframework.validation.FieldError fe) {
            field = fe.getField();
        } else {
            String[] codes = resolvable.getCodes();
            field = codes != null && codes.length > 0 ? codes[codes.length - 1] : "unknown";
        }
        return ApiResponse.FieldError.builder()
                .field(field)
                .message(resolvable.getDefaultMessage())
                .build();
    }

    /**
     * 未映射的路径（含已认证用户访问不存在的 /api 资源）返回 404，
     * 与 PRD "越权/不存在统一 404" 的语义保持一致，且不泄露资源是否存在。
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNoResourceFound(NoResourceFoundException ex) {
        log.debug("Resource not found: {}", ex.getResourcePath());
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ApiResponse.error(404, "Resource not found"));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleGenericException(Exception ex) {
        log.error("Unexpected error", ex);
        ApiResponse<Void> response = ApiResponse.error(500, "服务暂时不可用");
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
    }
}
