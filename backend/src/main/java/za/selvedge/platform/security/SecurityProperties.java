package za.selvedge.platform.security;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("selvedge.security")
public record SecurityProperties(String jwtSecret, Duration tokenTtl, List<String> corsOrigins) {

    public SecurityProperties {
        if (jwtSecret == null || jwtSecret.getBytes().length < 32) {
            throw new IllegalArgumentException("selvedge.security.jwt-secret must be at least 32 bytes");
        }
    }
}
