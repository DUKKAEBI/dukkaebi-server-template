package com.ducami.template.common.exception;

import lombok.Getter;

@Getter
public class DomainException extends RuntimeException {

  private final StatusCode statusCode;

  public DomainException(StatusCode statusCode) {
    super(statusCode.getMessage());
    this.statusCode = statusCode;
  }

  public DomainException(StatusCode statusCode, Throwable cause) {
    super(statusCode.getMessage(), cause);
    this.statusCode = statusCode;
  }

  public DomainException(StatusCode statusCode, String message) {
    super(message);
    this.statusCode = statusCode;
  }

  public DomainException(StatusCode statusCode, String message, Throwable cause) {
    super(message, cause);
    this.statusCode = statusCode;
  }

  public static DomainException of(StatusCode statusCode) {
    return new DomainException(statusCode);
  }

  public static DomainException of(StatusCode statusCode, Throwable cause) {
    return new DomainException(statusCode, cause);
  }

  public static DomainException of(StatusCode statusCode, String customMessage) {
    return new DomainException(statusCode, customMessage);
  }

  public static DomainException of(StatusCode statusCode, String customMessage, Throwable cause) {
    return new DomainException(statusCode, customMessage, cause);
  }
}
