package com.ducami.template.common.exception;

public enum DomainStatusCode implements StatusCode {
  INVALID_INPUT(CommonStatusCode.INVALID_INPUT),
  NOT_FOUND("요청한 항목을 찾을 수 없습니다.", CommonStatusCode.NOT_FOUND.getStatus());

  private final String message;
  private final int status;

  DomainStatusCode(CommonStatusCode code) {
    this(code.getMessage(), code.getStatus());
  }

  DomainStatusCode(String message, int status) {
    this.message = message;
    this.status = status;
  }

  @Override
  public String getCode() {
    return name();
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
