package com.camunda.tam.animalpic.model;

public record ApiError(
    String error,
    String message,
    int status,
    String requestId
) {}
