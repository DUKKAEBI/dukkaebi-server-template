package com.ducami.template.adapter.in.web;

import com.ducami.template.domain.exception.CommonStatusCode;
import com.ducami.template.domain.exception.DomainException;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.core.MethodParameter;
import org.springframework.core.annotation.MergedAnnotations;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.Errors;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.MatrixVariable;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
  private final Clock clock;

  GlobalExceptionHandler(Clock clock) {
    this.clock = clock;
  }

  @ExceptionHandler(DomainException.class)
  ApiResponse<Void> domain(DomainException ex) {
    var status = ex.getStatusCode();
    var error = new ErrorResponse(status.getCode(), ex.getMessage(), null, clock.instant());
    return ApiResponse.error(status.getStatus(), error);
  }

  @Override
  protected @Nullable ResponseEntity<Object> handleExceptionInternal(
      Exception ex,
      @Nullable Object body,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    var response = super.handleExceptionInternal(ex, body, headers, status, request);
    if (response == null) {
      return null;
    }
    return ResponseEntity.status(status)
        .headers(response.getHeaders())
        .contentType(MediaType.APPLICATION_JSON)
        .body(new BaseResponse<>(httpError(status, ex)));
  }

  @ExceptionHandler(Exception.class)
  ApiResponse<Void> unexpected(Exception ex) {
    log.error("Unhandled exception", ex);
    return ApiResponse.error(
        CommonStatusCode.INTERNAL_ERROR.getStatus(),
        ErrorResponse.internalServerError(clock.instant()));
  }

  private ErrorResponse httpError(HttpStatusCode statusCode, Exception ex) {
    var common = CommonStatusCode.fromHttpStatus(statusCode.value());
    if (common.isPresent()) {
      var code = common.get();
      var detail = code == CommonStatusCode.INVALID_INPUT ? validationDetail(ex) : null;
      return new ErrorResponse(code, detail, clock.instant());
    }
    HttpStatus status = HttpStatus.resolve(statusCode.value());
    String code = status == null ? "HTTP_" + statusCode.value() : status.name();
    return new ErrorResponse(code, "요청을 처리할 수 없습니다.", null, clock.instant());
  }

  private static @Nullable Map<String, String> validationDetail(Exception ex) {
    Map<String, String> detail = new LinkedHashMap<>();
    if (ex instanceof MethodArgumentNotValidException invalid) {
      addFieldErrors(detail, invalid.getBindingResult());
    } else if (ex instanceof HandlerMethodValidationException invalid) {
      for (var result : invalid.getParameterValidationResults()) {
        if (result instanceof ParameterErrors errors) {
          addFieldErrors(detail, errors);
        } else {
          String name = requestParameterName(result.getMethodParameter());
          for (var error : result.getResolvableErrors()) {
            detail.putIfAbsent(name, validationMessage(error));
          }
        }
      }
    }
    return detail.isEmpty() ? null : detail;
  }

  private static void addFieldErrors(Map<String, String> detail, Errors errors) {
    for (var error : errors.getFieldErrors()) {
      String message = error.isBindingFailure() ? "형식이 올바르지 않습니다." : validationMessage(error);
      detail.putIfAbsent(error.getField(), message);
    }
  }

  private static String requestParameterName(MethodParameter parameter) {
    var annotations = MergedAnnotations.from(parameter.getParameter());
    for (var type :
        List.of(
            RequestParam.class,
            PathVariable.class,
            RequestHeader.class,
            CookieValue.class,
            MatrixVariable.class,
            RequestPart.class)) {
      String name = annotations.get(type).getValue("name", String.class).orElse("");
      if (!name.isEmpty()) {
        return name;
      }
    }
    return Objects.requireNonNullElse(
        parameter.getParameterName(), "argument" + parameter.getParameterIndex());
  }

  private static String validationMessage(MessageSourceResolvable error) {
    return Objects.requireNonNullElse(
        error.getDefaultMessage(), CommonStatusCode.INVALID_INPUT.getMessage());
  }
}
