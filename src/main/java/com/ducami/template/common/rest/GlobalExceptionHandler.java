package com.ducami.template.common.rest;

import static com.ducami.template.common.exception.CommonStatusCode.CONFLICT;
import static com.ducami.template.common.exception.CommonStatusCode.CONTENT_TOO_LARGE;
import static com.ducami.template.common.exception.CommonStatusCode.INTERNAL_ERROR;
import static com.ducami.template.common.exception.CommonStatusCode.INVALID_INPUT;
import static com.ducami.template.common.exception.CommonStatusCode.SERVICE_UNAVAILABLE;

import com.ducami.template.common.exception.CommonStatusCode;
import com.ducami.template.common.exception.DomainException;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.ConstraintViolationException;
import java.io.IOException;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.HttpMediaTypeException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.context.request.async.AsyncRequestTimeoutException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.NoHandlerFoundException;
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
  public ApiResponse<Void> handleMethodArgumentNotValid(MethodArgumentNotValidException ex) {
    Map<String, String> details = new LinkedHashMap<>();
    for (var error : ex.getBindingResult().getAllErrors()) {
      String name = error instanceof FieldError field ? field.getField() : error.getObjectName();
      String message =
          error instanceof FieldError field && field.isBindingFailure()
              ? "형식이 올바르지 않습니다."
              : Objects.requireNonNullElse(error.getDefaultMessage(), INVALID_INPUT.getMessage());
      details.putIfAbsent(name, message);
    }
    return ApiResponse.error(INVALID_INPUT, details, clock.instant());
  }

  @ExceptionHandler(HandlerMethodValidationException.class)
  public ApiResponse<Void> handleHandlerMethodValidation(HandlerMethodValidationException ex) {
    if (ex.isForReturnValue()) {
      return ApiResponse.error(INTERNAL_ERROR, clock.instant());
    }
    Map<String, String> details = new LinkedHashMap<>();
    for (var result : ex.getParameterValidationResults()) {
      var parameter = result.getMethodParameter();
      String name =
          Objects.requireNonNullElse(
              parameter.getParameterName(), "argument" + parameter.getParameterIndex());
      for (var error : result.getResolvableErrors()) {
        String key = error instanceof FieldError field ? field.getField() : name;
        details.putIfAbsent(
            key, Objects.requireNonNullElse(error.getDefaultMessage(), INVALID_INPUT.getMessage()));
      }
    }
    return ApiResponse.error(INVALID_INPUT, details, clock.instant());
  }

  @ExceptionHandler(ConstraintViolationException.class)
  public ApiResponse<Void> handleConstraintViolation(ConstraintViolationException ex) {
    return ApiResponse.error(
        INVALID_INPUT,
        Objects.requireNonNullElse(ex.getMessage(), INVALID_INPUT.getMessage()),
        clock.instant());
  }

  @ExceptionHandler({
    MethodArgumentTypeMismatchException.class,
    HttpMessageNotReadableException.class,
    MissingRequestHeaderException.class,
    MissingServletRequestParameterException.class,
    MissingServletRequestPartException.class
  })
  public ApiResponse<Void> handleRequestConversionException() {
    return ApiResponse.error(INVALID_INPUT, clock.instant());
  }

  @ExceptionHandler(MaxUploadSizeExceededException.class)
  public ApiResponse<Void> handleMaxUploadSizeExceeded() {
    return ApiResponse.error(CONTENT_TOO_LARGE, clock.instant());
  }

  @ExceptionHandler(MultipartException.class)
  public ApiResponse<Void> handleMultipartFailure(
      MultipartException ex, HttpServletResponse response) {
    if (ex.contains(IOException.class)) {
      response.setHeader(HttpHeaders.RETRY_AFTER, "1");
      return ApiResponse.error(SERVICE_UNAVAILABLE, clock.instant());
    }
    return ApiResponse.error(INVALID_INPUT, clock.instant());
  }

  @ExceptionHandler(OptimisticLockingFailureException.class)
  public ApiResponse<Void> handleOptimisticLockingFailure() {
    return ApiResponse.error(CONFLICT, clock.instant());
  }

  @ExceptionHandler({
    PessimisticLockingFailureException.class,
    DataAccessResourceFailureException.class,
    CannotCreateTransactionException.class
  })
  public ApiResponse<Void> handleTemporaryPersistenceFailure(HttpServletResponse response) {
    response.setHeader(HttpHeaders.RETRY_AFTER, "1");
    return ApiResponse.error(SERVICE_UNAVAILABLE, clock.instant());
  }

  @ExceptionHandler({
    ErrorResponseException.class,
    HttpMediaTypeException.class,
    HttpRequestMethodNotSupportedException.class,
    ServletRequestBindingException.class,
    NoHandlerFoundException.class,
    NoResourceFoundException.class,
    AsyncRequestTimeoutException.class
  })
  public @Nullable ResponseEntity<BaseResponse<Void>> handleHttpException(
      org.springframework.web.ErrorResponse ex, HttpServletResponse response) {
    if (response.isCommitted()) {
      return null;
    }
    var status = ex.getStatusCode();
    var now = clock.instant();
    String fallback = status instanceof HttpStatus known ? known.name() : "HTTP_" + status.value();
    var error =
        CommonStatusCode.fromHttpStatus(status.value())
            .map(code -> new ErrorResponse(code, null, now))
            .orElseGet(() -> new ErrorResponse(fallback, "요청을 처리할 수 없습니다.", null, now));
    return ResponseEntity.status(status)
        .headers(ex.getHeaders())
        .contentType(MediaType.APPLICATION_JSON)
        .body(new BaseResponse<>(error));
  }

  @ExceptionHandler(Exception.class)
  public @Nullable ApiResponse<Void> handleException(Exception ex, HttpServletResponse response) {
    if (response.isCommitted() || ex instanceof AsyncRequestNotUsableException) {
      return null;
    }
    log.error("Unhandled {} at {}", ex.getClass().getName(), ex.getStackTrace());
    return ApiResponse.error(INTERNAL_ERROR, clock.instant());
  }
}
