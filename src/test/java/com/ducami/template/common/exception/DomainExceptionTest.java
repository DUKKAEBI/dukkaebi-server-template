package com.ducami.template.common.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

class DomainExceptionTest {

  @Test
  void exception_defaultMessage_usesOriginalStatusCode() {
    DomainException error = DomainException.of(DomainStatusCode.NOT_FOUND);

    assertSame(DomainStatusCode.NOT_FOUND, error.getStatusCode());
    assertEquals("NOT_FOUND", error.getStatusCode().getCode());
    assertEquals(404, error.getStatusCode().getStatus());
    assertEquals(DomainStatusCode.NOT_FOUND.getMessage(), error.getMessage());
  }

  @Test
  void exception_cause_preservesDefaultMessageAndCause() {
    var cause = new IllegalArgumentException("cause");
    DomainException error = DomainException.of(DomainStatusCode.INVALID_INPUT, cause);

    assertSame(cause, error.getCause());
    assertEquals(DomainStatusCode.INVALID_INPUT.getMessage(), error.getMessage());
  }

  @Test
  void exception_customMessage_keepsStatusCodeAndReplacesMessage() {
    DomainException error = DomainException.of(DomainStatusCode.INVALID_INPUT, "이름을 입력해 주세요.");

    assertSame(DomainStatusCode.INVALID_INPUT, error.getStatusCode());
    assertEquals("이름을 입력해 주세요.", error.getMessage());
  }

  @Test
  void exception_customMessageAndCause_preservesBoth() {
    var cause = new IllegalStateException("cause");
    DomainException error = DomainException.of(DomainStatusCode.NOT_FOUND, "항목이 없습니다.", cause);

    assertEquals("항목이 없습니다.", error.getMessage());
    assertSame(cause, error.getCause());
  }
}
