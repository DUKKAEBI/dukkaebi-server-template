package com.ducami.template.adapter.in.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ducami.template.domain.exception.DomainException;
import com.ducami.template.domain.exception.InvalidInputException;
import com.ducami.template.domain.exception.NotFoundException;
import com.ducami.template.domain.exception.StatusCode;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

class GlobalExceptionHandlerTest {

  private final MockMvc mvc =
      MockMvcBuilders.standaloneSetup(new ExampleController())
          .setControllerAdvice(new GlobalExceptionHandler())
          .build();

  @Test
  void request_unsupportedMethod_returns405WithAllowHeader() throws Exception {
    mvc.perform(get("/example"))
        .andExpect(status().isMethodNotAllowed())
        .andExpect(header().string(HttpHeaders.ALLOW, "POST"))
        .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"))
        .andExpect(jsonPath("$.message").value("이 경로에서 지원하지 않는 HTTP 메서드입니다."));
  }

  @Test
  void request_unsupportedMediaType_returns415WithAcceptHeader() throws Exception {
    mvc.perform(post("/example").contentType(MediaType.TEXT_PLAIN).content("hello"))
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(header().string(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE))
        .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"))
        .andExpect(jsonPath("$.message").value("지원하지 않는 요청 본문 형식입니다."));
  }

  @Test
  void response_unsupportedFormat_returns406WithErrorBody() throws Exception {
    mvc.perform(
            post("/example")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_PLAIN)
                .content("{}"))
        .andExpect(status().isNotAcceptable())
        .andExpect(jsonPath("$.code").value("NOT_ACCEPTABLE"))
        .andExpect(jsonPath("$.message").value("요청한 형식으로 응답할 수 없습니다."));
  }

  @Test
  void request_unreadableJson_returnsInvalidInput() throws Exception {
    mvc.perform(post("/example").contentType(MediaType.APPLICATION_JSON).content("{"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
        .andExpect(jsonPath("$.message").value("입력값이 올바르지 않습니다."));
  }

  @Test
  void domainError_serviceConflictCode_returnsDeclared409() throws Exception {
    mvc.perform(get("/example/conflict"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ALREADY_EXISTS"))
        .andExpect(jsonPath("$.message").value("이미 등록된 항목입니다."));
  }

  @Test
  void domainError_notFoundException_returnsOriginalCodeAnd404() throws Exception {
    mvc.perform(get("/example/missing"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("ITEM_NOT_FOUND"))
        .andExpect(jsonPath("$.message").value("항목을 찾을 수 없습니다."));
  }

  @Test
  void domainError_invalidInputException_returnsOriginalCodeAnd400() throws Exception {
    mvc.perform(get("/example/invalid"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_NAME"))
        .andExpect(jsonPath("$.message").value("이름을 입력해 주세요."));
  }

  @TestComponent
  @RestController
  static class ExampleController {
    @PostMapping(
        path = "/example",
        consumes = MediaType.APPLICATION_JSON_VALUE,
        produces = MediaType.APPLICATION_JSON_VALUE)
    void receive(@RequestBody Map<String, String> body) {}

    @GetMapping("/example/conflict")
    void conflict() {
      throw new DomainException(ExampleStatusCode.ALREADY_EXISTS);
    }

    @GetMapping("/example/missing")
    void missing() {
      throw new NotFoundException("ITEM_NOT_FOUND", "항목을 찾을 수 없습니다.");
    }

    @GetMapping("/example/invalid")
    void invalid() {
      throw new InvalidInputException("INVALID_NAME", "이름을 입력해 주세요.");
    }
  }

  private enum ExampleStatusCode implements StatusCode {
    ALREADY_EXISTS;

    @Override
    public String getCode() {
      return name();
    }

    @Override
    public int getStatus() {
      return 409;
    }

    @Override
    public String getMessage() {
      return "이미 등록된 항목입니다.";
    }
  }
}
