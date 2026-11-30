package com.ducami.template.common.exception;

/** Base of all business exceptions. {@code code} is the stable, machine-readable error code. */
public class DomainException extends RuntimeException {

  private final StatusCode statusCode;

  public DomainException(StatusCode statusCode) {
    this(statusCode, statusCode.getMessage());
  }

  public DomainException(StatusCode statusCode, Throwable cause) {
    this(statusCode, statusCode.getMessage(), cause);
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

  public static DomainException of(StatusCode statusCode, String message) {
    return new DomainException(statusCode, message);
  }

  public static DomainException of(StatusCode statusCode, String message, Throwable cause) {
    return new DomainException(statusCode, message, cause);
  }

  protected DomainException(String code, String message) {
    this(code, message, DomainStatusCode.INVALID_INPUT.getStatus());
  }

  DomainException(String code, String message, int status) {
    this(new ExplicitStatusCode(code, message, status));
  }

  public StatusCode getStatusCode() {
    return statusCode;
  }

  public String code() {
    return statusCode.getCode();
  }

  public int status() {
    return statusCode.getStatus();
  }

  private record ExplicitStatusCode(String code, String message, int status) implements StatusCode {
    @Override
    public String getCode() {
      return code;
    }

    @Override
    public String getMessage() {
      return message;
    }

    @Override
    public int getStatus() {
      return status;
    }
  }
}
