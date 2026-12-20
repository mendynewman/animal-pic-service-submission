package com.camunda.tam.animalpic.security;

import com.camunda.tam.animalpic.config.AppProperties;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.URI;
import java.util.Locale;

@Component
public class UrlGuard {
    private final AppProperties props;

    public UrlGuard(AppProperties props) {
        this.props = props;
    }

    public URI validateAndParseHttpsUri(String rawUrl) {
        URI uri = URI.create(rawUrl);
        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            throw new SecurityException("Only HTTPS URLs are permitted");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new SecurityException("Missing host in URL");
        }
        String normalizedHost = host.toLowerCase(Locale.ROOT);
        if (props.getAllowedHosts().stream().noneMatch(normalizedHost::equals)) {
            throw new SecurityException("Host not in allowlist");
        }
        try {
            for (InetAddress addr : InetAddress.getAllByName(normalizedHost)) {
                if (addr.isAnyLocalAddress() || addr.isLoopbackAddress() || addr.isLinkLocalAddress()
                        || addr.isSiteLocalAddress() || addr.isMulticastAddress()) {
                    throw new SecurityException("Resolved IP is restricted");
                }
            }
        } catch (SecurityException se) {
            throw se;
        } catch (Exception e) {
            throw new SecurityException("Unable to verify host safety");
        }
        return uri;
    }
}
