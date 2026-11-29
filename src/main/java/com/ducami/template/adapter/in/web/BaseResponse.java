package com.ducami.template.adapter.in.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.jspecify.annotations.Nullable;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record BaseResponse<T>(boolean success, @Nullable T data, @Nullable ErrorResponse error) {

  public BaseResponse(T data) {
    this(true, data, null);
  }

  public BaseResponse() {
    this(true, null, null);
  }

  public BaseResponse(ErrorResponse error) {
    this(false, null, error);
  }
}
