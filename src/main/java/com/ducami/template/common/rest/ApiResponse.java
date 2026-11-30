package com.ducami.template.common.rest;

import com.ducami.template.common.exception.StatusCode;
import java.time.Instant;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

public class ApiResponse<T> extends ResponseEntity<BaseResponse<T>> {

  public ApiResponse(BaseResponse<T> body, HttpStatusCode status) {
    super(allowsBody(status) ? body : null, headersFor(body), status);
  }

  public ApiResponse(int status) {
    this(new BaseResponse<>(), HttpStatusCode.valueOf(status));
  }

  public ApiResponse(int status, T data) {
    this(new BaseResponse<>(data), HttpStatusCode.valueOf(status));
  }

  public ApiResponse(int status, ErrorResponse error) {
    this(new BaseResponse<>(error), HttpStatusCode.valueOf(status));
  }

  public static <T> ApiResponse<T> success() {
    return new ApiResponse<>(200);
  }

  public static <T> ApiResponse<T> success(T data) {
    return new ApiResponse<>(200, data);
  }

  public static <T> ApiResponse<T> created() {
    return new ApiResponse<>(201);
  }

  public static <T> ApiResponse<T> created(T data) {
    return new ApiResponse<>(201, data);
  }

  public static <T> ApiResponse<T> of(int status) {
    return new ApiResponse<>(status);
  }

  public static <T> ApiResponse<T> of(int status, T data) {
    return new ApiResponse<>(status, data);
  }

  public static <T> ApiResponse<T> error(StatusCode code) {
    return error(code.getStatus(), new ErrorResponse(code));
  }

  static <T> ApiResponse<T> error(StatusCode code, Instant timestamp) {
    return error(code, code.getMessage(), timestamp);
  }

  static <T> ApiResponse<T> error(StatusCode code, Map<String, String> detail, Instant timestamp) {
    return error(code.getStatus(), new ErrorResponse(code, detail, timestamp));
  }

  static <T> ApiResponse<T> error(StatusCode code, String message, Instant timestamp) {
    return error(code.getStatus(), new ErrorResponse(code.getCode(), message, null, timestamp));
  }

  public static <T> ApiResponse<T> error(int status, ErrorResponse error) {
    return new ApiResponse<>(status, error);
  }

  public static <T> ApiResponse<T> error(int status, String code, String message) {
    return error(status, new ErrorResponse(code, message));
  }

  public static <T> ApiResponse<T> error(
      int status, String code, String message, Map<String, String> detail) {
    return error(status, new ErrorResponse(code, message, detail, Instant.now()));
  }

  private static boolean allowsBody(HttpStatusCode status) {
    return !status.is1xxInformational()
        && status.value() != 204
        && status.value() != 205
        && status.value() != 304;
  }

  private static HttpHeaders headersFor(BaseResponse<?> body) {
    if (body.success()) {
      return HttpHeaders.EMPTY;
    }
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_JSON);
    return headers;
  }
}
