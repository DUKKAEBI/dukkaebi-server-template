package com.ducami.template.common.rest;

import com.ducami.template.common.exception.CommonStatusCode;
import com.ducami.template.common.exception.DomainException;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.ConstraintViolationException;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.ConversionNotSupportedException;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler {

  private final Clock clock;

  @ExceptionHandler(DomainException.class)
  public ApiResponse<Void> handleDomainException(DomainException ex) {
    var code = ex.getStatusCode();
    return ApiResponse.error(
        code, Objects.requireNonNullElse(ex.getMessage(), code.getMessage()), clock.instant());
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ApiResponse<Void> handleValidationException(MethodArgumentNotValidException ex) {
    return validationError(RequestValidationDetails.from(ex.getBindingResult()));
  }

  @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
  public ResponseEntity<BaseResponse<Void>> handleMethodNotAllowedException(
      HttpRequestMethodNotSupportedException ex) {
    return springError(ex);
  }

  @ExceptionHandler(ConstraintViolationException.class)
  public ApiResponse<Void> handleConstraintViolationException(ConstraintViolationException ex) {
    Map<String, String> details = new LinkedHashMap<>();
    ex.getConstraintViolations()
        .forEach(violation -> details.put(violation.getPropertyPath().toString(), violation.getMessage()));
    return validationError(details);
  }

  @ExceptionHandler(MissingServletRequestParameterException.class)
  public ApiResponse<Void> handleMissingServletRequestParameterException(
      MissingServletRequestParameterException ex) {
    return ApiResponse.error(
        CommonStatusCode.INVALID_INPUT, "필수 파라미터가 누락되었습니다: " + ex.getParameterName(), clock.instant());
  }

  @ExceptionHandler(MissingServletRequestPartException.class)
  public ApiResponse<Void> handleMissingServletRequestPartException(
      MissingServletRequestPartException ex) {
    return ApiResponse.error(
        CommonStatusCode.INVALID_INPUT,
        "필수 파일 파트가 누락되었습니다: " + ex.getRequestPartName(),
        clock.instant());
  }

  @ExceptionHandler(MaxUploadSizeExceededException.class)
  public ApiResponse<Void> handleMaxUploadSizeExceededException(MaxUploadSizeExceededException ex) {
    return error(CommonStatusCode.CONTENT_TOO_LARGE);
  }

  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  public ApiResponse<Void> handleMethodArgumentTypeMismatchException(
      MethodArgumentTypeMismatchException ex) {
    return ApiResponse.error(
        CommonStatusCode.INVALID_INPUT, "파라미터 타입이 잘못되었습니다: " + ex.getName(), clock.instant());
  }

  @ExceptionHandler(IllegalArgumentException.class)
  public ApiResponse<Void> handleIllegalArgumentException(IllegalArgumentException ex) {
    return ApiResponse.error(
        CommonStatusCode.INVALID_INPUT,
        Objects.requireNonNullElse(ex.getMessage(), "잘못된 요청 파라미터입니다."),
        clock.instant());
  }

  @ExceptionHandler(NoResourceFoundException.class)
  public ApiResponse<Void> handleNoResourceFoundException(NoResourceFoundException ex) {
    return error(CommonStatusCode.NOT_FOUND);
  }

  @ExceptionHandler(HandlerMethodValidationException.class)
  public ApiResponse<Void> handleHandlerMethodValidationException(
      HandlerMethodValidationException ex) {
    if (ex.isForReturnValue()) {
      return error(CommonStatusCode.INTERNAL_ERROR);
    }
    return validationError(RequestValidationDetails.from(ex));
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ApiResponse<Void> handleHttpMessageNotReadableException(HttpMessageNotReadableException ex) {
    return error(CommonStatusCode.INVALID_INPUT);
  }

  @ExceptionHandler(Exception.class)
  public @Nullable ResponseEntity<BaseResponse<Void>> handleException(Exception ex, HttpServletResponse response) {
    if (response.isCommitted() || ex instanceof AsyncRequestNotUsableException) {
      return null;
    }
    if (ex instanceof org.springframework.web.ErrorResponse springException) {
      return springError(springException);
    }
    if (ex instanceof TypeMismatchException && !(ex instanceof ConversionNotSupportedException)) {
      return error(CommonStatusCode.INVALID_INPUT);
    }
    log.error("Unexpected error occurred", ex);
    return error(CommonStatusCode.INTERNAL_ERROR);
  }

  private ApiResponse<Void> validationError(Map<String, String> details) {
    var code = CommonStatusCode.INVALID_INPUT;
    return ApiResponse.error(code.getStatus(), new ErrorResponse(code, details, clock.instant()));
  }

  private ApiResponse<Void> error(CommonStatusCode code) {
    return ApiResponse.error(code, code.getMessage(), clock.instant());
  }

  private ResponseEntity<BaseResponse<Void>> springError(org.springframework.web.ErrorResponse ex) {
    var status = ex.getStatusCode();
    var timestamp = clock.instant();
    String fallback = status instanceof HttpStatus known ? known.name() : "HTTP_" + status.value();
    var error =
        CommonStatusCode.fromHttpStatus(status.value())
            .map(code -> new ErrorResponse(code, null, timestamp))
            .orElseGet(() -> new ErrorResponse(fallback, "요청을 처리할 수 없습니다.", null, timestamp));
    return ResponseEntity.status(status)
        .headers(ex.getHeaders())
        .contentType(MediaType.APPLICATION_JSON)
        .body(new BaseResponse<>(error));
  }
}
