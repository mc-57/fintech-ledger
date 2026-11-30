package com.example.security;

import com.example.health.HealthController;
import com.example.user.controller.AuthController;
import com.example.user.entity.UserEntity;
import com.example.user.repository.UserRepository;
import com.example.user.service.AuthService;
import com.example.user.service.UserService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.hamcrest.Matchers.hasItem;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        HealthController.class,
        AuthController.class
        },
        properties = {
                "app.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
                "app.jwt.issuer=fintech-ledger-test",
                "app.jwt.expiration-seconds=900"
})
@Import({
        SecurityConfig.class,
        JwtConfig.class,
        JwtService.class,
        AuthService.class,
        DatabaseUserDetailsService.class,
        SecurityIntegrationTest.TestController.class
})
class SecurityIntegrationTest {

    @RestController
    static class TestController {

        @GetMapping("/test/protected")
        public String protectedEndpoint() {
            return "OK";
        }

        @PostMapping("/test/protected")
        public String protectedPost() {
            return "CREATED";
        }

        /**
         * Exposes the authenticated identity and authorities
         * for verifying JWT authentication mapping.
         *
         * Only available within the test context.
         */
        @GetMapping("/test/identity")
        public Map<String, Object> identity(Authentication authentication) {

            return Map.of(
                    "email", authentication.getName(),
                    "authorities", authentication.getAuthorities()
                            .stream()
                            .map(GrantedAuthority::getAuthority)
                            .toList()
            );
        }
    }

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtEncoder jwtEncoder;

    private static final String EMAIL = "test@example.com";
    private static final String PASSWORD = "test-password";

    @BeforeEach
    void setUp() {

        UserEntity user = new UserEntity(
                "Test User",
                EMAIL,
                passwordEncoder.encode(PASSWORD)
        );

        // Simulate retrieving a registered user from PostgreSQL.
        when(userRepository.findByEmail(EMAIL))
                .thenReturn(Optional.of(user));
    }

    @Test
    void shouldAllowHealthCheckWithoutAuthentication()
            throws Exception {

        mockMvc.perform(get("/healthz"))
                .andExpect(status().isOk());
    }

    /**
     * Verifies that a protected GET endpoint cannot be accessed
     * without a JWT access token.
     *
     * Expected: HTTP 401 Unauthorized.
     */
    @Test
    void shouldRejectUnauthenticatedRequest()
            throws Exception {

        // ACT & ASSERT: Send a request without an Authorization header.
        mockMvc.perform(get("/test/protected"))
                .andExpect(status().isUnauthorized());
    }

    /**
     * Verifies that incorrect login credentials are rejected
     * without issuing a JWT.
     *
     * Returns a generic error message to avoid revealing
     * whether the email or password is incorrect.
     */
    @Test
    void shouldRejectInvalidLoginCredentials()
            throws Exception {

        // ACT: Submit a registered email with an incorrect password.
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                                "email": "%s",
                                "password": "wrong-password"
                            }
                            """.formatted(EMAIL)))

                // ASSERT: Verify the structured authentication error.
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.message").value("Invalid email or password"))
                .andExpect(jsonPath("$.accessToken").doesNotExist());
    }

    /**
     * Verifies that modifying a signed JWT's payload invalidates
     * its signature and prevents unauthorized access.
     *
     * Expected: HTTP 401 Unauthorized.
     */
    @Test
    void shouldRejectTamperedJwt() throws Exception {

        // ARRANGE: Obtain a valid signed JWT.
        String accessToken = obtainAccessToken();

        // Separate the JWT into header, payload and signature.
        String[] parts = accessToken.split("\\.");

        // Modify the payload while retaining the original signature.
        String tamperedPayload = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(
                        """
                        {"sub":"test@example.com","roles":["ROLE_ADMIN"]}
                        """.getBytes(StandardCharsets.UTF_8)
                );

        String tamperedToken =
                parts[0] + "." + tamperedPayload + "." + parts[2];

        // ACT & ASSERT: The server must reject the modified token.
        mockMvc.perform(get("/test/protected")
                        .header(HttpHeaders.AUTHORIZATION,
                                "Bearer " + tamperedToken))
                .andExpect(status().isUnauthorized());
    }

    /**
     * Verifies that valid user credentials result in a successful
     * login and issuance of a JWT access token.
     *
     * UserRepository is mocked, but credential verification
     * and JWT signing use the actual Spring Security components.
     *
     * Expected: HTTP 200 with a non-empty access token
     * and Bearer token type.
     */
    @Test
    void shouldIssueJwtForValidCredentials()
            throws Exception {

        // ARRANGE: Registered test user is prepared in setUp().

        // ACT: Submit valid credentials to the login endpoint.
        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                            "email": "%s",
                            "password": "%s"
                        }
                        """.formatted(EMAIL,PASSWORD)))

                // ASSERT: Verify successful login and token response.
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"));
    }

    /**
     * Verifies that unauthenticated users cannot perform
     * protected write operations.
     *
     * Expected: HTTP 401 Unauthorized.
     */
    @Test
    void shouldRejectUnauthenticatedPostRequest() throws Exception {

        mockMvc.perform(post("/test/protected"))
                .andExpect(status().isUnauthorized());
    }

    /**
     * Verifies that a valid JWT grants access to
     * protected write operations.
     */
    @Test
    void shouldAllowAuthenticatedPostRequest() throws Exception {

        String accessToken = obtainAccessToken();

        mockMvc.perform(post("/test/protected")
                        .header(HttpHeaders.AUTHORIZATION,
                                "Bearer " + accessToken))
                .andExpect(status().isOk());
    }

    /**
     * Verifies that a JWT issued during login can authenticate
     * a subsequent protected API request.
     */
    @Test
    void shouldAllowProtectedRequestWithValidJwt() throws Exception {

        // ARRANGE: Obtain a valid JWT through the login endpoint.
        String accessToken = obtainAccessToken();

        // ACT & ASSERT: Access a protected endpoint using the token.
        mockMvc.perform(get("/test/protected")
                        .header(HttpHeaders.AUTHORIZATION,
                                "Bearer " + accessToken))
                .andExpect(status().isOk());
    }

    /**
     * Verifies that a correctly signed JWT is rejected
     * when its expiration timestamp has passed.
     *
     * Expected: HTTP 401 Unauthorized.
     */
    @Test
    void shouldRejectExpiredJwt() throws Exception {

        Instant now = Instant.now();

        // ARRANGE: Construct claims for an already expired token.
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("fintech-ledger-test")
                .subject(EMAIL)
                .issuedAt(now.minusSeconds(1800))
                .expiresAt(now.minusSeconds(300))
                .claim("roles", List.of("ROLE_USER"))
                .build();

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256)
                .build();

        // Generate a valid signature using the configured test secret.
        String expiredToken = jwtEncoder.encode(
                JwtEncoderParameters.from(header, claims)
        ).getTokenValue();

        // ACT & ASSERT: A valid signature does not override expiration.
        mockMvc.perform(get("/test/protected")
                        .header(HttpHeaders.AUTHORIZATION,
                                "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized());
    }

    /**
     * Verifies that HTTP Basic authentication is no longer accepted
     * after migrating to JWT-based authentication.
     *
     * Even valid credentials must be rejected when submitted
     * through the old authentication mechanism.
     *
     * Expected: HTTP 401 Unauthorized.
     */
    @Test
    void shouldRejectHttpBasicAuthentication() throws Exception {

        // Submit valid credentials using the obsolete authentication mechanism.
        mockMvc.perform(get("/test/protected")
                        .with(httpBasic(EMAIL, PASSWORD)))
                .andExpect(status().isUnauthorized());
    }

    /**
     * Verifies that Spring Security reconstructs the authenticated
     * user's identity and authorities from a valid JWT.
     *
     * Ensures our custom JwtAuthenticationConverter correctly
     * maps the "roles" claim without duplicating the ROLE_ prefix.
     */
    @Test
    void shouldMapJwtIdentityAndAuthorities() throws Exception {

        // ARRANGE: Obtain a signed JWT through successful login.
        String accessToken = obtainAccessToken();

        // ACT: Request the authenticated identity using the JWT.
        mockMvc.perform(get("/test/identity")
                        .header(HttpHeaders.AUTHORIZATION,
                                "Bearer " + accessToken))

                // ASSERT: Verify the reconstructed identity and role.
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(EMAIL))
                .andExpect(jsonPath("$.authorities").value(hasItem("ROLE_USER")));
    }

    /**
     * Obtains a real signed JWT through the Login endpoint.
     *
     * Reused by tests that require an authenticated user,
     * avoiding duplication of Login request and token extraction logic.
     */
    private String obtainAccessToken() throws Exception {

        String responseBody = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "email": "%s",
                                    "password": "%s"
                                }
                                """.formatted(EMAIL, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return JsonPath.read(responseBody, "$.accessToken");
    }
}
