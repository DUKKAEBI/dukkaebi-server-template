package com.ducami.template.domain.exception;

/** Base of all business exceptions. {@code code} is the stable, machine-readable error code. */
public abstract class DomainException extends RuntimeException {

  private final String code;

  protected DomainException(String code, String message) {
    super(message);
    this.code = code;
  }

  public String code() {
    return code;
  }
}
