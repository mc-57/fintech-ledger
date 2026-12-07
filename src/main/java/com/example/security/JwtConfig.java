package com.example.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.util.Base64;

/**
 * Configures JWT signing and validation using HS256.
 *
 * HS256 is a symmetric signing algorithm, meaning the same
 * secret key is used to generate and verify JWT signatures.
 */
@Configuration
public class JwtConfig {

    /**
     * Creates a shared cryptographic key for JWT signing
     * and signature verification.
     */
    @Bean
    public SecretKey jwtSecretKey(
            @Value("${app.jwt.secret}") String secret) {

        // Recover the original key bytes from the Base64-encoded string.
        byte[] keyBytes = Base64.getDecoder().decode(secret);

        // HS256 requires a minimum key length of 256 bits (32 bytes).
        if (keyBytes.length < 32) {
            throw new IllegalArgumentException(
                    "JWT secret must be at least 256 bits");
        }

        return new SecretKeySpec(keyBytes, "HmacSHA256");
    }

    /**
     * Configures JWT generation and signing.
     *
     * Responsibilities:
     * - Base64URL-encode the header and payload.
     * - Generate a signature using HMAC-SHA256 and the secret key.
     * - Assemble the header, payload and signature into a signed JWT.
     */
    @Bean
    public JwtEncoder jwtEncoder(SecretKey secretKey) {

        return NimbusJwtEncoder.withSecretKey(secretKey)
                .algorithm(MacAlgorithm.HS256)
                .build();
    }

    /**
     * Configures JWT decoding and validation.
     *
     * Responsibilities:
     * - Decode the received JWT.
     * - Verify its signature using the shared secret key.
     * - Validate the issuer and standard timestamp claims.
     *
     * Signature verification does not require storing the
     * original JWT or signature on the server.
     */
    @Bean
    public JwtDecoder jwtDecoder(
            SecretKey secretKey,
            @Value("${app.jwt.issuer}") String issuer) {

        // Restrict signature verification to HS256.
        NimbusJwtDecoder decoder = NimbusJwtDecoder
                .withSecretKey(secretKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();

        // Validate the expected issuer, expiration and not-before timestamps.
        decoder.setJwtValidator(
                JwtValidators.createDefaultWithIssuer(issuer));

        return decoder;
    }

    /**
     * Maps roles from a validated JWT into Spring Security authorities.
     */
    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {

        JwtGrantedAuthoritiesConverter authoritiesConverter =
                new JwtGrantedAuthoritiesConverter();

        // Read authorities from our custom "roles" claim.
        authoritiesConverter.setAuthoritiesClaimName("roles");

        // Preserve existing ROLE_ prefix without adding another prefix.
        authoritiesConverter.setAuthorityPrefix("");

        JwtAuthenticationConverter authenticationConverter =
                new JwtAuthenticationConverter();

        authenticationConverter.setJwtGrantedAuthoritiesConverter(
                authoritiesConverter);

        return authenticationConverter;
    }
}