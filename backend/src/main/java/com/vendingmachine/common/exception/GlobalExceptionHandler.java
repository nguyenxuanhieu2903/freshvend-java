package com.vendingmachine.common.exception;

import com.vendingmachine.common.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.UUID;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleResourceNotFoundException(ResourceNotFoundException ex, HttpServletRequest request) {
        return buildErrorResponse(HttpStatus.NOT_FOUND, ex.getErrorCode(), ex.getMessage(), request,
                "Resource not found: {}");
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleNoResourceFoundException(NoResourceFoundException ex, HttpServletRequest request) {
        log.warn("Path not found: {} (RequestId: {})", ex.getResourcePath(), getOrCreateRequestId(request));
        return buildErrorResponse(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Đường dẫn tài nguyên không tồn tại.", request, null);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiErrorResponse> handleMethodNotSupportedException(HttpRequestMethodNotSupportedException ex, HttpServletRequest request) {
        log.warn("HTTP method not supported: {} (RequestId: {})", ex.getMethod(), getOrCreateRequestId(request));
        return buildErrorResponse(HttpStatus.METHOD_NOT_ALLOWED, ErrorCode.METHOD_NOT_ALLOWED, "Phương thức HTTP không được hỗ trợ.", request, null);
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiErrorResponse> handleBusinessException(BusinessException ex, HttpServletRequest request) {
        String requestId = getOrCreateRequestId(request);
        log.warn("Business rule violation: {} [{}] (RequestId: {})", ex.getErrorCode(), ex.getMessage(), requestId);
        return ResponseEntity.status(ex.getHttpStatus())
                .body(ApiErrorResponse.of(ex.getErrorCode(), ex.getMessage(), requestId));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidationException(MethodArgumentNotValidException ex, HttpServletRequest request) {
        FieldError quantityError = ex.getBindingResult().getFieldError("quantity");
        if (quantityError != null) {
            String message = quantityError.getDefaultMessage() != null ? quantityError.getDefaultMessage() : "Chỉ có thể đặt 1 sản phẩm mỗi lần.";
            return buildErrorResponse(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_QUANTITY, message, request,
                    "Validation failed on quantity: {}");
        }

        String details = ex.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining("; "));
        String message = details.isEmpty() ? "Dữ liệu không hợp lệ. Vui lòng thử lại." : details;
        return buildErrorResponse(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, message, request,
                "Validation failed: {}");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiErrorResponse> handleTypeMismatchException(MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        // e.g. a non-UUID orderId in /api/v1/admin/reconciliation/orders/{orderId}
        return buildErrorResponse(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR,
                "Tham số '" + ex.getName() + "' không hợp lệ.", request,
                "Request parameter type mismatch: {}");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleUnreadableMessageException(HttpMessageNotReadableException ex, HttpServletRequest request) {
        // e.g. malformed JSON or an unknown enum value such as decision="DELETE_ORDER"
        return buildErrorResponse(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR,
                "Dữ liệu gửi lên không đúng định dạng.", request,
                "Unreadable request body: {}");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleGenericException(Exception ex, HttpServletRequest request) {
        String requestId = getOrCreateRequestId(request);
        log.error("Unhandled server exception occurred (RequestId: {})", requestId, ex);
        // Do not expose internal stack trace or SQL exception details to customers
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiErrorResponse.of(ErrorCode.INTERNAL_SERVER_ERROR, "Đã có lỗi hệ thống xảy ra. Vui lòng thử lại sau.", requestId));
    }

    private ResponseEntity<ApiErrorResponse> buildErrorResponse(HttpStatus status, String errorCode, String message,
                                                                HttpServletRequest request, String warnTemplate) {
        String requestId = getOrCreateRequestId(request);
        if (warnTemplate != null) {
            log.warn(warnTemplate + " (RequestId: {})", message, requestId);
        }
        return ResponseEntity.status(status).body(ApiErrorResponse.of(errorCode, message, requestId));
    }

    private String getOrCreateRequestId(HttpServletRequest request) {
        String headerRequestId = request.getHeader("X-Request-Id");
        if (headerRequestId != null && !headerRequestId.isBlank()) {
            return headerRequestId;
        }
        return UUID.randomUUID().toString();
    }
}
