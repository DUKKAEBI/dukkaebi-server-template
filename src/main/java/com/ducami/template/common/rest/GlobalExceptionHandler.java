package com.ducami.template.common.rest;

import com.ducami.template.common.exception.CommonStatusCode;
import com.ducami.template.common.exception.DomainException;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Clock;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.ConversionNotSupportedException;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler {

  private final Clock clock;

  @ExceptionHandler(DomainException.class)
  public ApiResponse<Void> handleDomainException(DomainException ex) {
    return ApiResponse.error(ex.getStatusCode(), ex.getMessage(), clock.instant());
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public @Nullable ResponseEntity<BaseResponse<Void>> handleMethodArgumentNotValidException(
      MethodArgumentNotValidException ex, HttpServletResponse response) {
    return handleMvcError(ex, RequestValidationDetails.from(ex), response);
  }

  @ExceptionHandler(HandlerMethodValidationException.class)
  public @Nullable ResponseEntity<BaseResponse<Void>> handleHandlerMethodValidationException(
      HandlerMethodValidationException ex, HttpServletResponse response) {
    var detail = ex.isForReturnValue() ? null : RequestValidationDetails.from(ex);
    return handleMvcError(ex, detail, response);
  }

  @ExceptionHandler(Exception.class)
  public @Nullable ResponseEntity<BaseResponse<Void>> handleException(
      Exception ex, HttpServletResponse response) {
    if (response.isCommitted() || ex instanceof AsyncRequestNotUsableException) {
      return null;
    }
    if (ex instanceof org.springframework.web.ErrorResponse mvc) {
      return handleMvcError(mvc, null, response);
    }
    if (ex instanceof HttpMessageNotReadableException
        || (ex instanceof TypeMismatchException && !(ex instanceof ConversionNotSupportedException))) {
      var code = CommonStatusCode.INVALID_INPUT;
      return ApiResponse.error(code, code.getMessage(), clock.instant());
    }
    log.error("Unhandled exception", ex);
    return ApiResponse.error(
        CommonStatusCode.INTERNAL_ERROR.getStatus(),
        ErrorResponse.internalServerError(clock.instant()));
  }

  private @Nullable ResponseEntity<BaseResponse<Void>> handleMvcError(
      org.springframework.web.ErrorResponse mvc,
      @Nullable Map<String, String> detail,
      HttpServletResponse response) {
    if (response.isCommitted()) {
      return null;
    }
    var status = mvc.getStatusCode();
    var timestamp = clock.instant();
    String fallback = status instanceof HttpStatus known ? known.name() : "HTTP_" + status.value();
    var error =
        CommonStatusCode.fromHttpStatus(status.value())
            .map(code -> new ErrorResponse(code, detail, timestamp))
            .orElseGet(() -> new ErrorResponse(fallback, "요청을 처리할 수 없습니다.", null, timestamp));
    return ResponseEntity.status(status)
        .headers(mvc.getHeaders())
        .contentType(MediaType.APPLICATION_JSON)
        .body(new BaseResponse<>(error));
  }
}
