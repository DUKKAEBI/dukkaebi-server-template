package com.ducami.template.common.rest;

import com.ducami.template.common.exception.CommonStatusCode;
import com.ducami.template.common.exception.StatusCode;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(
    String code, String message, @Nullable Map<String, String> detail, Instant timestamp) {

  public ErrorResponse {
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(message, "message");
    Objects.requireNonNull(timestamp, "timestamp");
    detail = detail == null || detail.isEmpty() ? null : Map.copyOf(detail);
  }

  public ErrorResponse(String code, String message) {
    this(code, message, null, Instant.now());
  }

  public ErrorResponse(StatusCode code) {
    this(code, null, Instant.now());
  }

  public ErrorResponse(StatusCode code, @Nullable Map<String, String> detail, Instant timestamp) {
    this(code.getCode(), code.getMessage(), detail, timestamp);
  }

  public static ErrorResponse internalServerError() {
    return internalServerError(Instant.now());
  }

  public static ErrorResponse internalServerError(Instant timestamp) {
    return new ErrorResponse(CommonStatusCode.INTERNAL_ERROR, null, timestamp);
  }
}
