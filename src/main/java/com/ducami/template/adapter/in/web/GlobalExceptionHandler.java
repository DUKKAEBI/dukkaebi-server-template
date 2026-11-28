package com.ducami.template.adapter.in.web;

import com.ducami.template.domain.exception.DomainException;
import com.ducami.template.domain.exception.NotFoundException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
  private static final ErrorResponse INTERNAL_ERROR =
      new ErrorResponse("INTERNAL_ERROR", "서버 오류가 발생했습니다.");

  @ExceptionHandler(NotFoundException.class)
  ResponseEntity<ErrorResponse> notFound(NotFoundException e) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(new ErrorResponse(e.code(), e.getMessage()));
  }

  @ExceptionHandler(DomainException.class)
  ResponseEntity<ErrorResponse> domain(DomainException e) {
    return ResponseEntity.badRequest().body(new ErrorResponse(e.code(), e.getMessage()));
  }

  @Override
  protected ResponseEntity<Object> createResponseEntity(
      @Nullable Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
    HttpStatus status = HttpStatus.resolve(statusCode.value());
    ErrorResponse error =
        switch (status) {
          case BAD_REQUEST -> new ErrorResponse("INVALID_INPUT", "입력값이 올바르지 않습니다.");
          case NOT_FOUND -> new ErrorResponse(status.name(), "요청한 경로를 찾을 수 없습니다.");
          case METHOD_NOT_ALLOWED ->
              new ErrorResponse(status.name(), "이 경로에서 지원하지 않는 HTTP 메서드입니다.");
          case NOT_ACCEPTABLE -> new ErrorResponse(status.name(), "요청한 형식으로 응답할 수 없습니다.");
          case UNSUPPORTED_MEDIA_TYPE -> new ErrorResponse(status.name(), "지원하지 않는 요청 본문 형식입니다.");
          case INTERNAL_SERVER_ERROR -> INTERNAL_ERROR;
          case null -> new ErrorResponse("HTTP_" + statusCode.value(), "요청을 처리할 수 없습니다.");
          default -> new ErrorResponse(status.name(), "요청을 처리할 수 없습니다.");
        };
    return ResponseEntity.status(statusCode)
        .headers(headers)
        .contentType(MediaType.APPLICATION_JSON)
        .body(error);
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ErrorResponse> unexpected(Exception e) {
    log.error("Unhandled exception", e);
    return ResponseEntity.internalServerError().body(INTERNAL_ERROR);
  }
}
