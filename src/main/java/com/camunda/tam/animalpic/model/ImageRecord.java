package com.camunda.tam.animalpic.model;

public record ImageRecord(
    long id,
    String animal,
    String provider,
    String sourceUrl,
    String fileName,
    String contentType,
    long sizeBytes,
    String sha256,
    String fetchedAt,
    String status,
    boolean staleFallback
) {}
