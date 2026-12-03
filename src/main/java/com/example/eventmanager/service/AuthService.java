package com.example.eventmanager.service;

import com.example.eventmanager.model.User;
import com.example.eventmanager.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;

/**
 * Session-based authentication. Passwords are stored as salted PBKDF2 hashes;
 * the session keeps only the user id, never a password or token.
 */
@Service
public class AuthService {

    public static final String SESSION_USER_ID = "authUserId";

    private static final int PBKDF2_ITERATIONS = 120_000;
    private static final int KEY_LENGTH_BITS = 256;
    private static final int SALT_BYTES = 16;

    private final UserRepository userRepo;
    private final SecureRandom random = new SecureRandom();

    public AuthService(UserRepository userRepo) {
        this.userRepo = userRepo;
    }

    // ---------- Login / session ----------

    /** Validates credentials and, on success, stores the user id in the session. */
    public Optional<User> login(String email, String password, HttpSession session) {
        if (email == null || password == null) return Optional.empty();
        Optional<User> user = userRepo.findByEmailIgnoreCase(email.trim());
        if (user.isEmpty() || !verifyPassword(password, user.get())) return Optional.empty();
        session.setAttribute(SESSION_USER_ID, user.get().getId());
        return user;
    }

    public void logout(HttpSession session) {
        if (session != null) {
            session.removeAttribute(SESSION_USER_ID);
            session.invalidate();
        }
    }

    /** The authenticated user for this request, or empty when not signed in. */
    public Optional<User> currentUser(HttpServletRequest request) {
        return currentUser(request.getSession(false));
    }

    public Optional<User> currentUser(HttpSession session) {
        if (session == null) return Optional.empty();
        Object id = session.getAttribute(SESSION_USER_ID);
        if (id == null) return Optional.empty();
        return userRepo.findById((Long) id);
    }

    // ---------- Registration ----------

    /** Creates an account whose username becomes the public display name. */
    public User register(String email, String username, String password) {
        String normalized = email.trim().toLowerCase();
        byte[] salt = new byte[SALT_BYTES];
        random.nextBytes(salt);
        User user = new User(normalized, username.trim(), hashPassword(password, salt),
                Base64.getEncoder().encodeToString(salt), username.trim());
        return userRepo.save(user);
    }

    // ---------- Password hashing ----------

    public String hashPassword(String password, byte[] salt) {
        try {
            javax.crypto.spec.PBEKeySpec spec = new javax.crypto.spec.PBEKeySpec(
                    password.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS);
            javax.crypto.SecretKeyFactory factory =
                    javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            byte[] hash = factory.generateSecret(spec).getEncoded();
            spec.clearPassword();
            return Base64.getEncoder().encodeToString(hash);
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException("Unable to hash password", e);
        }
    }

    private boolean verifyPassword(String password, User user) {
        byte[] salt;
        try {
            salt = Base64.getDecoder().decode(user.getSalt());
        } catch (IllegalArgumentException e) {
            return false;
        }
        String candidate = hashPassword(password, salt);
        return java.security.MessageDigest.isEqual(
                candidate.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                user.getPasswordHash().getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
