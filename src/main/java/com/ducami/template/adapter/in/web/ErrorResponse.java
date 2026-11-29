package com.ducami.template.adapter.in.web;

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
}
