package com.ducami.template.common.exception;

/** A business rule / invariant was violated by the input (mapped to HTTP 400). */
public class InvalidInputException extends DomainException {

  public InvalidInputException(String code, String message) {
    super(code, message);
  }
}
