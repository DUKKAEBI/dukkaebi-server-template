package com.ducami.template.common.exception;

import java.util.Optional;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum CommonStatusCode implements StatusCode {
  INVALID_INPUT(400, "입력값이 올바르지 않습니다."),
  UNAUTHORIZED(401, "인증이 필요합니다."),
  FORBIDDEN(403, "요청을 수행할 권한이 없습니다."),
  NOT_FOUND(404, "요청한 경로를 찾을 수 없습니다."),
  METHOD_NOT_ALLOWED(405, "이 경로에서 지원하지 않는 HTTP 메서드입니다."),
  NOT_ACCEPTABLE(406, "요청한 형식으로 응답할 수 없습니다."),
  CONFLICT(409, "요청이 리소스의 현재 상태와 충돌합니다."),
  CONTENT_TOO_LARGE(413, "요청 본문의 크기가 허용 한도를 초과했습니다."),
  UNSUPPORTED_MEDIA_TYPE(415, "지원하지 않는 요청 본문 형식입니다."),
  TOO_MANY_REQUESTS(429, "요청이 너무 많습니다. 잠시 후 다시 시도해 주세요."),
  INTERNAL_ERROR(500, "서버 오류가 발생했습니다."),
  SERVICE_UNAVAILABLE(503, "일시적으로 서비스를 이용할 수 없습니다.");

  private final int status;
  private final String message;

  @Override
  public String getCode() {
    return name();
  }

  public static Optional<CommonStatusCode> fromHttpStatus(int status) {
    for (var code : values()) {
      if (code.status == status) {
        return Optional.of(code);
      }
    }
    return Optional.empty();
  }
}
