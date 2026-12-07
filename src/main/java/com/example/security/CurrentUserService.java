package com.example.security;

import com.example.user.entity.UserEntity;
import com.example.user.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationTrustResolver;
import org.springframework.security.authentication.AuthenticationTrustResolverImpl;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/**
 * Centralizes access to the currently authenticated user.
 *
 * Retrieves the user's verified identity from Spring Security's
 * SecurityContext and resolves it to a registered database user.
 *
 * Security:
 * Never trust client-supplied user IDs to establish identity
 * or determine resource ownership. Identity must originate
 * from a successfully authenticated security context.
 *
 * Used by account and transfer services to assign ownership
 * and enforce resource-level authorization.
 */
@Service
public class CurrentUserService {

    private final UserRepository userRepository;

    // Distinguishes authenticated users from anonymous identities
    // using Spring Security's built-in trust evaluation.
    private final AuthenticationTrustResolver trustResolver =
            new AuthenticationTrustResolverImpl();

    public CurrentUserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /**
     * Resolves the authenticated identity to its corresponding
     * UserEntity in the database.
     *
     * The JWT subject (sub) contains the authenticated user's
     * email, which is exposed through Authentication.getName().
     *
     * @return the registered user associated with the current request
     * @throws AccessDeniedException if authentication is missing,
     *         invalid, or the registered user no longer exists
     */
    public UserEntity getCurrentUser() {

        // Retrieve the authentication established by Spring Security.
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        // Require a genuinely authenticated user before resolving
        // their identity from the database.
        //
        // AuthenticationTrustResolver verifies that:
        // 1. The Authentication object is not null.
        // 2. The authentication is marked as authenticated.
        // 3. The identity is not anonymous.
        //
        // Checking isAuthenticated() alone is insufficient because
        // Spring Security can mark anonymous tokens as authenticated.
        if (!trustResolver.isAuthenticated(authentication)) {
            throw new AccessDeniedException("Authentication required");
        }

        // Retrieve the verified email from the authenticated JWT subject.
        String email = authentication.getName();

        // Resolve the authenticated identity to an existing database user.
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new AccessDeniedException(
                        "Authenticated user no longer exists"));
    }
}