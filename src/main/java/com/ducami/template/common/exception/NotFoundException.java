package com.ducami.template.common.exception;

/** A requested aggregate does not exist (mapped to HTTP 404). */
public class NotFoundException extends DomainException {

  public NotFoundException(String code, String message) {
    super(code, message, DomainStatusCode.NOT_FOUND.getStatus());
  }
}
