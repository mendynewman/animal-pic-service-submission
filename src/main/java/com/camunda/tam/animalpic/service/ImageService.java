package com.camunda.tam.animalpic.service;

import com.camunda.tam.animalpic.config.AppProperties;
import com.camunda.tam.animalpic.exception.ExternalApiException;
import com.camunda.tam.animalpic.exception.ImageNotFoundException;
import com.camunda.tam.animalpic.model.ImageRecord;
import com.camunda.tam.animalpic.repository.ImageRepository;
import com.camunda.tam.animalpic.security.UrlGuard;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;

@Service
public class ImageService {
    private static final Logger log = LoggerFactory.getLogger(ImageService.class);

    private final AppProperties props;
    private final UrlGuard urlGuard;
    private final ImageRepository repository;
    private final ObjectMapper mapper = new ObjectMapper();
    private HttpClient httpClient;
    private Path storageRoot;

    public ImageService(AppProperties props, UrlGuard urlGuard, ImageRepository repository) {
        this.props = props;
        this.urlGuard = urlGuard;
        this.repository = repository;
    }

    @PostConstruct
    public void init() throws IOException {
        this.storageRoot = Paths.get(props.getStorageDir()).toAbsolutePath().normalize();
        Files.createDirectories(storageRoot);
        this.httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofMillis(props.getConnectTimeoutMs()))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    }

    public ImageRecord fetchAndStore(String requestedAnimal) {
        String requestId = Optional.ofNullable(MDC.get("requestId")).orElse(UUID.randomUUID().toString());
        String primary = (requestedAnimal == null || requestedAnimal.isBlank()) ? "dog" : requestedAnimal.toLowerCase(Locale.ROOT);
        List<String> chain = buildFailoverChain(primary);

        for (String animal : chain) {
            long start = System.currentTimeMillis();
            try {
                String imageUrl = resolveImageUrl(animal, requestId);
                URI safeImageUri = urlGuard.validateAndParseHttpsUri(imageUrl);
                byte[] bytes = downloadImageBytes(safeImageUri, animal, requestId);
                String contentType = detectImageType(bytes);
                String sha256 = sha256Hex(bytes);

                long latency = System.currentTimeMillis() - start;
                repository.logAudit(requestId, "external_api_call", animal, "SUCCESS", latency, safeImageUri.getHost());
                log.info("event=external_api_call provider={} latencyMs={} bytes={} sha256={} outcome=SUCCESS",
                    animal, latency, bytes.length, sha256);

                Optional<ImageRecord> existing = repository.findBySha256(sha256);
                if (existing.isPresent()) {
                    ImageRecord e = existing.get();
                    return new ImageRecord(e.id(), e.animal(), e.provider(), e.sourceUrl(), e.fileName(),
                        e.contentType(), e.sizeBytes(), e.sha256(), e.fetchedAt(), "DEDUPLICATED", false);
                }

                String ext = contentType.equals("image/png") ? ".png" : contentType.equals("image/webp") ? ".webp" : contentType.equals("image/gif") ? ".gif" : ".jpg";
                String fileName = animal + "_" + sha256.substring(0, 12) + ext;
                Path target = storageRoot.resolve(fileName).normalize();
                if (!target.startsWith(storageRoot)) {
                    throw new SecurityException("Path traversal blocked");
                }

                long diskStart = System.currentTimeMillis();
                Files.write(target, bytes);
                log.info("event=disk_save file={} bytes={} latencyMs={} outcome=SUCCESS",
                    fileName, bytes.length, System.currentTimeMillis() - diskStart);

                return repository.insertImage(animal, animal, safeImageUri.toString(), fileName, contentType, bytes.length, sha256);
            } catch (Exception ex) {
                long latency = System.currentTimeMillis() - start;
                repository.logAudit(requestId, "external_api_call", animal, "FAILED", latency, ex.getClass().getSimpleName());
                log.warn("event=external_api_call provider={} latencyMs={} outcome=FAILED reason={}",
                    animal, latency, ex.getClass().getSimpleName());
            }
        }

        if (props.isAllowStaleFallback()) {
            Optional<ImageRecord> latest = repository.findLatest(Optional.empty());
            if (latest.isPresent()) {
                ImageRecord r = latest.get();
                log.info("event=stale_fallback file={} outcome=DEGRADED", r.fileName());
                return new ImageRecord(r.id(), r.animal(), r.provider(), r.sourceUrl(), r.fileName(),
                    r.contentType(), r.sizeBytes(), r.sha256(), r.fetchedAt(), "STALE_FALLBACK", true);
            }
        }

        throw new ExternalApiException("All configured animal APIs failed");
    }

    public ImageRecord getLatestMetadata(Optional<String> animal) {
        return repository.findLatest(animal)
            .orElseThrow(() -> new ImageNotFoundException("No image found"));
    }

    public byte[] readImageBytes(ImageRecord record) {
        Path target = storageRoot.resolve(record.fileName()).normalize();
        if (!target.startsWith(storageRoot) || !Files.exists(target)) {
            throw new ImageNotFoundException("Stored image file missing");
        }
        try {
            return Files.readAllBytes(target);
        } catch (IOException e) {
            throw new ImageNotFoundException("Unable to read stored image");
        }
    }

    public List<ImageRecord> listImages(int limit, int offset) {
        return repository.listImages(Math.min(Math.max(limit, 1), 100), Math.max(offset, 0));
    }

    public boolean probeProviders() {
        List<String> probes = List.of(
            "https://dog.ceo/api/breeds/image/random",
            "https://api.thecatapi.com/v1/images/search",
            "https://randomfox.ca/floof/"
        );
        int ok = 0;
        for (String url : probes) {
            try {
                URI uri = urlGuard.validateAndParseHttpsUri(url);
                HttpRequest req = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(2))
                    .GET()
                    .build();
                HttpResponse<Void> res = httpClient.send(req, HttpResponse.BodyHandlers.discarding());
                if (res.statusCode() >= 200 && res.statusCode() < 300) ok++;
            } catch (Exception ignored) { }
        }
        return ok > 0;
    }

    private String resolveImageUrl(String animal, String requestId) throws Exception {
        String endpoint = switch (animal) {
            case "cat" -> "https://api.thecatapi.com/v1/images/search";
            case "fox" -> "https://randomfox.ca/floof/";
            default -> "https://dog.ceo/api/breeds/image/random";
        };
        URI uri = urlGuard.validateAndParseHttpsUri(endpoint);
        HttpRequest req = HttpRequest.newBuilder(uri)
            .timeout(Duration.ofMillis(props.getReadTimeoutMs()))
            .header("X-Request-Id", requestId)
            .GET()
            .build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new IOException("Non-2xx from provider");
        }
        JsonNode root = mapper.readTree(resp.body());
        return switch (animal) {
            case "cat" -> root.get(0).get("url").asText();
            case "fox" -> root.get("image").asText();
            default -> root.get("message").asText();
        };
    }

    private byte[] downloadImageBytes(URI uri, String animal, String requestId) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(uri)
            .timeout(Duration.ofMillis(props.getReadTimeoutMs()))
            .header("X-Request-Id", requestId)
            .GET()
            .build();
        HttpResponse<byte[]> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofByteArray());
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new IOException("Image download failed");
        }
        byte[] body = resp.body();
        if (body.length == 0 || body.length > props.getMaxImageBytes()) {
            throw new IllegalArgumentException("Image size outside limits");
        }
        return body;
    }

    private String detectImageType(byte[] b) {
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            return "image/png";
        }
        if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return "image/webp";
        }
        if (b.length >= 6 && b[0] == 'G' && b[1] == 'I' && b[2] == 'F' && b[3] == '8'
                && (b[4] == '7' || b[4] == '9') && b[5] == 'a') {
            return "image/gif";
        }
        throw new IllegalArgumentException("Unsupported or invalid image magic bytes");
    }

    private String sha256Hex(byte[] bytes) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] digest = md.digest(bytes);
        StringBuilder sb = new StringBuilder();
        for (byte x : digest) sb.append(String.format("%02x", x));
        return sb.toString();
    }

    private List<String> buildFailoverChain(String primary) {
        LinkedHashSet<String> set = new LinkedHashSet<>();
        set.add(primary);
        set.add("dog");
        set.add("cat");
        set.add("fox");
        return new ArrayList<>(set);
    }

    public List<ImageRecord> fetchAndStoreBatch(String requestedAnimal, int count) {
        int clamped = Math.min(Math.max(count, 1), 10);
        List<ImageRecord> results = new ArrayList<>(clamped);
        for (int i = 0; i < clamped; i++) {
            results.add(fetchAndStore(requestedAnimal));
        }
        return results;
    }
}