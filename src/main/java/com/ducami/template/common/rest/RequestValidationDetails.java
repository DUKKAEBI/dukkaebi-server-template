package com.ducami.template.common.rest;

import com.ducami.template.common.exception.CommonStatusCode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.core.MethodParameter;
import org.springframework.core.annotation.MergedAnnotations;
import org.springframework.validation.Errors;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.MatrixVariable;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

final class RequestValidationDetails {

  private RequestValidationDetails() {}

  static Map<String, String> from(Errors errors) {
    Map<String, String> details = new LinkedHashMap<>();
    for (var error : errors.getAllErrors()) {
      if (error instanceof FieldError field) {
        String message = field.isBindingFailure() ? "형식이 올바르지 않습니다." : messageOf(field);
        details.putIfAbsent(field.getField(), message);
      } else {
        details.putIfAbsent(error.getObjectName(), messageOf(error));
      }
    }
    return details;
  }

  static Map<String, String> from(HandlerMethodValidationException ex) {
    Map<String, String> details = new LinkedHashMap<>();
    for (var result : ex.getParameterValidationResults()) {
      if (result instanceof ParameterErrors errors) {
        from(errors).forEach(details::putIfAbsent);
      } else {
        String name = requestName(result.getMethodParameter());
        for (var error : result.getResolvableErrors()) {
          details.putIfAbsent(name, messageOf(error));
        }
      }
    }
    return details;
  }

  private static String requestName(MethodParameter parameter) {
    var annotations = MergedAnnotations.from(parameter.getParameter());
    for (var type :
        List.of(
            RequestParam.class,
            PathVariable.class,
            RequestHeader.class,
            CookieValue.class,
            MatrixVariable.class,
            RequestPart.class)) {
      String name = annotations.get(type).getValue("name", String.class).orElse("");
      if (!name.isEmpty()) {
        return name;
      }
    }
    return Objects.requireNonNullElse(
        parameter.getParameterName(), "argument" + parameter.getParameterIndex());
  }

  private static String messageOf(MessageSourceResolvable error) {
    return Objects.requireNonNullElse(
        error.getDefaultMessage(), CommonStatusCode.INVALID_INPUT.getMessage());
  }
}
