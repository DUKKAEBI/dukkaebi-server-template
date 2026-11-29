package com.ducami.template.domain.exception;

/** Base of all business exceptions. {@code code} is the stable, machine-readable error code. */
public class DomainException extends RuntimeException {

  private final String code;
  private final int status;

  public DomainException(StatusCode statusCode) {
    this(statusCode.getCode(), statusCode.getMessage(), statusCode.getStatus());
  }

  protected DomainException(String code, String message) {
    this(code, message, 400);
  }

  DomainException(String code, String message, int status) {
    super(message);
    this.code = code;
    this.status = status;
  }

  public String code() {
    return code;
  }

  public int status() {
    return status;
  }
}
