package com.ducami.template.common.exception;

/** Implemented by each service's business error codes. */
public interface StatusCode {

  String getCode();

  int getStatus();

  String getMessage();
}
