package com.ducami.template.adapter.in.web;

/** Common error body shared by every Dukkaebi service: {"code": "...", "message": "..."}. */
public record ErrorResponse(String code, String message) {}
