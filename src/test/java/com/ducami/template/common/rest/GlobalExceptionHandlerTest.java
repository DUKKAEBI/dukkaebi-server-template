package com.ducami.template.common.rest;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ducami.template.common.exception.CommonStatusCode;
import com.ducami.template.common.exception.DomainException;
import com.ducami.template.common.exception.StatusCode;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Valid;
import jakarta.validation.Validation;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.InstantSource;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.core.MethodParameter;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

class GlobalExceptionHandlerTest {

  private static final Instant REQUEST_TIME = Instant.parse("2026-01-02T03:04:05Z");
  private static final String ITEM_RESPONSE = "{\"success\":true,\"data\":{\"name\":\"두깨비\"}}";
  private final MockMvc mvc = mvcWithClock(Clock.fixed(REQUEST_TIME, ZoneOffset.UTC));

  private static MockMvc mvcWithClock(Clock clock) {
    return MockMvcBuilders.standaloneSetup(new ExampleController())
        .setControllerAdvice(new GlobalExceptionHandler(clock))
        .build();
  }

  private static ResultMatcher errorWithoutDetail(String code, String message) {
    return content()
        .json(
            """
            {"success":false,"error":{"code":"%s","message":"%s","timestamp":"%s"}}
            """
                .formatted(code, message, REQUEST_TIME),
            JsonCompareMode.STRICT);
  }

  @Test
  void request_getItem_returns200WithData() throws Exception {
    mvc.perform(get("/example/item"))
        .andExpect(status().isOk())
        .andExpect(content().json(ITEM_RESPONSE, JsonCompareMode.STRICT));
  }

  @Test
  void request_createItem_returns201WithData() throws Exception {
    mvc.perform(
            post("/example").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"두깨비\"}"))
        .andExpect(status().isCreated())
        .andExpect(content().json(ITEM_RESPONSE, JsonCompareMode.STRICT));
  }

  @Test
  void request_withoutData_returns200AndOmitsDataAndError() throws Exception {
    mvc.perform(get("/example/empty"))
        .andExpect(status().isOk())
        .andExpect(content().json("{\"success\":true}", JsonCompareMode.STRICT));
  }

  @Test
  void request_unsupportedMethod_returns405WithAllowHeader() throws Exception {
    mvc.perform(get("/example"))
        .andExpect(status().isMethodNotAllowed())
        .andExpect(header().string(HttpHeaders.ALLOW, "POST"))
        .andExpect(errorWithoutDetail("METHOD_NOT_ALLOWED", "이 경로에서 지원하지 않는 HTTP 메서드입니다."));
  }

  @Test
  void request_unsupportedMediaType_returns415WithAcceptHeader() throws Exception {
    mvc.perform(post("/example").contentType(MediaType.TEXT_PLAIN).content("hello"))
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(header().string(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE))
        .andExpect(errorWithoutDetail("UNSUPPORTED_MEDIA_TYPE", "지원하지 않는 요청 본문 형식입니다."));
  }

  @Test
  void response_unsupportedFormat_returns406WithErrorBody() throws Exception {
    mvc.perform(
            post("/example")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_PLAIN)
                .content("{}"))
        .andExpect(status().isNotAcceptable())
        .andExpect(errorWithoutDetail("NOT_ACCEPTABLE", "요청한 형식으로 응답할 수 없습니다."));
  }

  @Test
  void request_unreadableJson_returnsInvalidInput() throws Exception {
    mvc.perform(post("/example").contentType(MediaType.APPLICATION_JSON).content("{"))
        .andExpect(status().isBadRequest())
        .andExpect(errorWithoutDetail("INVALID_INPUT", "입력값이 올바르지 않습니다."));
  }

  @Test
  void domainError_customMessage_keepsServiceCodeAndInjectedTime() throws Exception {
    mvc.perform(get("/example/conflict"))
        .andExpect(status().isConflict())
        .andExpect(errorWithoutDetail("ALREADY_EXISTS", "같은 이름의 항목이 이미 있습니다."));
  }

  @Test
  void response_serviceStatusCode_buildsErrorWithDeclaredStatus() throws Exception {
    var result =
        mvc.perform(get("/example/direct-conflict"))
            .andExpect(status().isConflict())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.success").value(false))
            .andExpect(jsonPath("$.error.code").value("ALREADY_EXISTS"))
            .andExpect(jsonPath("$.error.message").value("이미 등록된 항목입니다."))
            .andExpect(jsonPath("$.error.detail").doesNotHaveJsonPath())
            .andReturn();
    String timestamp =
        JsonPath.read(result.getResponse().getContentAsString(), "$.error.timestamp");
    assertDoesNotThrow(() -> Instant.parse(timestamp));
  }

  @Test
  void errorBody_serviceStatusCode_usesDefaultMessageAndTimestamp() {
    var error = new ErrorResponse(ExampleStatusCode.ALREADY_EXISTS);

    assertEquals("ALREADY_EXISTS", error.code());
    assertEquals("이미 등록된 항목입니다.", error.message());
    assertNull(error.detail());
    assertNotNull(error.timestamp());
  }

  @Test
  void domainError_commonForbiddenCode_returns403() throws Exception {
    mvc.perform(get("/example/forbidden"))
        .andExpect(status().isForbidden())
        .andExpect(errorWithoutDetail("FORBIDDEN", "요청을 수행할 권한이 없습니다."));
  }

  @ParameterizedTest
  @CsvSource({
    "429, TOO_MANY_REQUESTS, 요청이 너무 많습니다. 잠시 후 다시 시도해 주세요.",
    "410, GONE, 요청을 처리할 수 없습니다.",
    "499, HTTP_499, 요청을 처리할 수 없습니다."
  })
  void httpError_responseStatusException_preservesStatusAndPublicMessage(
      int httpStatus, String code, String message) throws Exception {
    mvc.perform(get("/example/status").param("status", Integer.toString(httpStatus)))
        .andExpect(status().is(httpStatus))
        .andExpect(errorWithoutDetail(code, message));
  }

  @Test
  void domainError_missingItem_returnsOriginalCodeAnd404() throws Exception {
    mvc.perform(get("/example/missing"))
        .andExpect(status().isNotFound())
        .andExpect(errorWithoutDetail("ITEM_NOT_FOUND", "항목을 찾을 수 없습니다."));
  }

  @Test
  void domainError_invalidName_returnsOriginalCodeAnd400() throws Exception {
    mvc.perform(get("/example/invalid"))
        .andExpect(status().isBadRequest())
        .andExpect(errorWithoutDetail("INVALID_NAME", "이름을 입력해 주세요."));
  }

  @Test
  void request_invalidField_returnsFieldMessageAndTimestamp() throws Exception {
    String expected =
        """
        {
          "success": false,
          "error": {
            "code": "INVALID_INPUT",
            "message": "입력값이 올바르지 않습니다.",
            "detail": {"name":"이름을 입력해 주세요."},
            "timestamp": "%s"
          }
        }
        """
            .formatted(REQUEST_TIME);
    mvc.perform(
            post("/example").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\" \"}"))
        .andExpect(status().isBadRequest())
        .andExpect(content().json(expected, JsonCompareMode.STRICT));
  }

  @Test
  void request_invalidQueryParameter_returnsParameterMessage() throws Exception {
    mvc.perform(get("/example/page").param("page", "0"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
        .andExpect(jsonPath("$.error.detail.pageNumber").value("페이지는 1 이상이어야 합니다."));
  }

  @Test
  void request_nonNumericPage_returns400WithoutRejectedValue() throws Exception {
    mvc.perform(get("/example/page").param("page", "invalid-private-value"))
        .andExpect(status().isBadRequest())
        .andExpect(errorWithoutDetail("INVALID_INPUT", "입력값이 올바르지 않습니다."));
  }

  @Test
  void request_missingQueryParameter_returnsInvalidInput() throws Exception {
    mvc.perform(get("/example/page"))
        .andExpect(status().isBadRequest())
        .andExpect(errorWithoutDetail("INVALID_INPUT", "입력값이 올바르지 않습니다."));
  }

  @Test
  void request_missingMultipartFile_returnsInvalidInput() throws Exception {
    mvc.perform(multipart("/example/upload"))
        .andExpect(status().isBadRequest())
        .andExpect(errorWithoutDetail("INVALID_INPUT", "입력값이 올바르지 않습니다."));
  }

  @Test
  void unexpected_illegalArgument_returns500WithoutExceptionMessage() throws Exception {
    var exception = new IllegalArgumentException("internal implementation error");
    mvc.perform(get("/example/exception").requestAttr("exception", exception))
        .andExpect(status().isInternalServerError())
        .andExpect(errorWithoutDetail("INTERNAL_ERROR", "서버 오류가 발생했습니다."));
  }

  @Test
  void request_invalidObject_returnsDetailUnderObjectName() throws Exception {
    var errors = new BeanPropertyBindingResult(new ExampleForm(""), "exampleForm");
    errors.reject("invalidForm", "입력 조합을 확인해 주세요.");
    var method = ExampleController.class.getDeclaredMethod("receive", ExampleForm.class);
    var exception = new MethodArgumentNotValidException(new MethodParameter(method, 0), errors);

    mvc.perform(get("/example/exception").requestAttr("exception", exception))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
        .andExpect(jsonPath("$.error.detail.exampleForm").value("입력 조합을 확인해 주세요."));
  }

  @Test
  void request_constraintViolation_returnsValidationMessage() throws Exception {
    try (var factory = Validation.buildDefaultValidatorFactory()) {
      var violations = factory.getValidator().validate(new ExampleForm(""));
      var exception = new ConstraintViolationException(violations);

      mvc.perform(get("/example/exception").requestAttr("exception", exception))
          .andExpect(status().isBadRequest())
          .andExpect(errorWithoutDetail("INVALID_INPUT", "name: 이름을 입력해 주세요."));
    }
  }

  @Test
  void request_uploadLimitExceeded_returns413() throws Exception {
    var exception = new MaxUploadSizeExceededException(1024);
    mvc.perform(get("/example/exception").requestAttr("exception", exception))
        .andExpect(status().isContentTooLarge())
        .andExpect(errorWithoutDetail("CONTENT_TOO_LARGE", "요청 본문의 크기가 허용 한도를 초과했습니다."));
  }

  @Test
  void request_malformedMultipart_returns400() throws Exception {
    var exception = new MultipartException("invalid boundary");
    mvc.perform(get("/example/exception").requestAttr("exception", exception))
        .andExpect(status().isBadRequest())
        .andExpect(header().doesNotExist(HttpHeaders.RETRY_AFTER))
        .andExpect(errorWithoutDetail("INVALID_INPUT", "입력값이 올바르지 않습니다."));
  }

  @Test
  void persistence_concurrentUpdate_returns409() throws Exception {
    var exception = new OptimisticLockingFailureException("stale version");
    mvc.perform(get("/example/exception").requestAttr("exception", exception))
        .andExpect(status().isConflict())
        .andExpect(errorWithoutDetail("CONFLICT", "요청이 리소스의 현재 상태와 충돌합니다."));
  }

  @Test
  void temporaryFailures_return503WithRetryAfterOneSecond() throws Exception {
    var failures =
        List.of(
            new MultipartException(
                "upload failed", new IllegalStateException(new IOException("disk"))),
            new PessimisticLockingFailureException("lock unavailable"),
            new DataAccessResourceFailureException("database unavailable"),
            new CannotCreateTransactionException("no connection"));
    for (var exception : failures) {
      mvc.perform(get("/example/exception").requestAttr("exception", exception))
          .andExpect(status().isServiceUnavailable())
          .andExpect(header().string(HttpHeaders.RETRY_AFTER, "1"))
          .andExpect(errorWithoutDetail("SERVICE_UNAVAILABLE", "일시적으로 서비스를 이용할 수 없습니다."));
    }
  }

  @Test
  void response_invalidReturnValue_returns500WithoutValidationDetail() throws Exception {
    mvc.perform(get("/example/invalid-result"))
        .andExpect(status().isInternalServerError())
        .andExpect(errorWithoutDetail("INTERNAL_ERROR", "서버 오류가 발생했습니다."));
  }

  @Test
  void response_exceptionAfterFlush_preservesSentBodyAndStatus() throws Exception {
    mvc.perform(get("/example/committed"))
        .andExpect(status().isOk())
        .andExpect(content().string("already sent"));
  }

  @Test
  void unexpected_failure_returnsOnlyPublicErrorFields() throws Exception {
    mvc.perform(get("/example/failure"))
        .andExpect(status().isInternalServerError())
        .andExpect(errorWithoutDetail("INTERNAL_ERROR", "서버 오류가 발생했습니다."));
  }

  @Test
  void unexpected_failure_readsClockOnEachResponse() throws Exception {
    AtomicReference<Instant> now = new AtomicReference<>(REQUEST_TIME);
    InstantSource time = now::get;
    MockMvc changingMvc = mvcWithClock(time.withZone(ZoneOffset.UTC));
    changingMvc
        .perform(get("/example/failure"))
        .andExpect(jsonPath("$.error.timestamp").value(REQUEST_TIME.toString()));

    Instant later = REQUEST_TIME.plusSeconds(10);
    now.set(later);
    changingMvc
        .perform(get("/example/failure"))
        .andExpect(jsonPath("$.error.timestamp").value(later.toString()));
  }

  record ExampleForm(@NotBlank(message = "이름을 입력해 주세요.") String name) {}

  @TestComponent
  @RestController
  static class ExampleController {
    @PostMapping("/example/upload")
    void upload(@RequestPart("file") MultipartFile file) {}

    @GetMapping("/example/exception")
    void raiseException(@RequestAttribute("exception") Exception exception) throws Exception {
      throw exception;
    }

    @PostMapping(
        path = "/example",
        consumes = MediaType.APPLICATION_JSON_VALUE,
        produces = MediaType.APPLICATION_JSON_VALUE)
    ApiResponse<ExampleForm> receive(@Valid @RequestBody ExampleForm body) {
      return ApiResponse.created(body);
    }

    @GetMapping("/example/item")
    ApiResponse<Map<String, String>> getItem() {
      return ApiResponse.success(Map.of("name", "두깨비"));
    }

    @GetMapping("/example/empty")
    ApiResponse<Void> empty() {
      return ApiResponse.success();
    }

    @GetMapping("/example/page")
    ApiResponse<Integer> page(
        @RequestParam("page") @Min(value = 1, message = "페이지는 1 이상이어야 합니다.") int pageNumber) {
      return ApiResponse.success(pageNumber);
    }

    @GetMapping("/example/invalid-result")
    @NotBlank(message = "internal return value constraint")
    String invalidResult() {
      return "";
    }

    @GetMapping("/example/committed")
    void committed(HttpServletResponse response) throws IOException {
      response.getWriter().write("already sent");
      response.flushBuffer();
      throw new ResponseStatusException(HttpStatusCode.valueOf(429));
    }

    @GetMapping("/example/failure")
    void failure() {
      throw new IllegalStateException("internal diagnostic for logging only");
    }

    @GetMapping("/example/conflict")
    void conflict() {
      throw DomainException.of(ExampleStatusCode.ALREADY_EXISTS, "같은 이름의 항목이 이미 있습니다.");
    }

    @GetMapping("/example/direct-conflict")
    ApiResponse<Void> directConflict() {
      return ApiResponse.error(ExampleStatusCode.ALREADY_EXISTS);
    }

    @GetMapping("/example/forbidden")
    void forbidden() {
      throw DomainException.of(CommonStatusCode.FORBIDDEN);
    }

    @GetMapping("/example/status")
    void responseStatus(@RequestParam("status") int status) {
      throw new ResponseStatusException(HttpStatusCode.valueOf(status), "internal diagnostic");
    }

    @GetMapping("/example/missing")
    void missing() {
      throw DomainException.of(ExampleStatusCode.ITEM_NOT_FOUND);
    }

    @GetMapping("/example/invalid")
    void invalid() {
      throw DomainException.of(ExampleStatusCode.INVALID_NAME);
    }
  }

  private enum ExampleStatusCode implements StatusCode {
    ALREADY_EXISTS(409, "이미 등록된 항목입니다."),
    ITEM_NOT_FOUND(404, "항목을 찾을 수 없습니다."),
    INVALID_NAME(400, "이름을 입력해 주세요.");

    private final int status;
    private final String message;

    ExampleStatusCode(int status, String message) {
      this.status = status;
      this.message = message;
    }

    @Override
    public String getCode() {
      return name();
    }

    @Override
    public int getStatus() {
      return status;
    }

    @Override
    public String getMessage() {
      return message;
    }
  }
}
