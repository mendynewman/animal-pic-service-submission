package com.camunda.tam.animalpic.controller;

import com.camunda.tam.animalpic.model.ImageRecord;
import com.camunda.tam.animalpic.security.RateLimiterService;
import com.camunda.tam.animalpic.service.ImageService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/images")
public class ImageController {
    private final ImageService imageService;
    private final RateLimiterService rateLimiter;

    public ImageController(ImageService imageService, RateLimiterService rateLimiter) {
        this.imageService = imageService;
        this.rateLimiter = rateLimiter;
    }

    @Operation(summary = "Fetch one or more animal images from external APIs, validate, deduplicate, and store")
    @PostMapping("/fetch")
    public ResponseEntity<?> fetch(
            @RequestParam(required = false, defaultValue = "dog") String animal,
            @RequestParam(required = false, defaultValue = "1") int count,
            HttpServletRequest request) {
        rateLimiter.checkOrThrow(request.getRemoteAddr());
        int clamped = Math.min(Math.max(count, 1), 10);

        if (clamped == 1) {
            ImageRecord record = imageService.fetchAndStore(animal);
            return ResponseEntity.ok()
                .header("X-Image-Status", record.status())
                .header("X-Stale-Fallback", String.valueOf(record.staleFallback()))
                .body(record);
        }

        List<ImageRecord> records = imageService.fetchAndStoreBatch(animal, clamped);
        boolean anyFallback = records.stream().anyMatch(ImageRecord::staleFallback);
        return ResponseEntity.ok()
            .header("X-Batch-Count", String.valueOf(records.size()))
            .header("X-Stale-Fallback", String.valueOf(anyFallback))
            .body(records);
    }

    @Operation(summary = "Retrieve the latest stored image binary")
    @GetMapping("/latest")
    public ResponseEntity<byte[]> latest(@RequestParam(required = false) String animal) {
        ImageRecord record = imageService.getLatestMetadata(Optional.ofNullable(animal));
        byte[] bytes = imageService.readImageBytes(record);
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(record.contentType()))
            .header("X-Content-Type-Options", "nosniff")
            .header("X-Image-Id", String.valueOf(record.id()))
            .header("X-Image-Sha256", record.sha256())
            .body(bytes);
    }

    @Operation(summary = "List stored image metadata records")
    @GetMapping
    public List<ImageRecord> list(
            @RequestParam(defaultValue = "20") int limit,
            @RequestParam(defaultValue = "0") int offset) {
        return imageService.listImages(limit, offset);
    }
}