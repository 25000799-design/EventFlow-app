package com.example.eventmanager.service;

import com.example.eventmanager.model.Event;
import com.example.eventmanager.model.ShareLink;
import com.example.eventmanager.model.User;
import com.example.eventmanager.repository.ShareLinkRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Creates and revokes Canva-style event invite links. Tokens are 24 chars of
 * 128-bit randomness from a 62-symbol alphabet — unguessable and URL-safe.
 */
@Service
public class ShareLinkService {

    private static final String ALPHABET =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
    private static final int TOKEN_LENGTH = 24;

    private final ShareLinkRepository shareRepo;
    private final com.example.eventmanager.repository.EventRepository eventRepo;
    private final SecureRandom random = new SecureRandom();

    public ShareLinkService(ShareLinkRepository shareRepo,
                            com.example.eventmanager.repository.EventRepository eventRepo) {
        this.shareRepo = shareRepo;
        this.eventRepo = eventRepo;
    }

    /** All links for events owned by this user, newest first. */
    public List<ShareLink> linksForOwner(User owner) {
        return shareRepo.findByEventOwnerOrderByCreatedAtDesc(owner);
    }

    /** Latest active link for an event, if any. */
    public Optional<ShareLink> activeLink(Long eventId) {
        return shareRepo.findFirstByEventIdAndRevokedAtIsNullOrderByIdDesc(eventId);
    }

    /**
     * Resolves a token from an invite URL to its live link. Returns empty for
     * unknown, revoked, or malformed tokens — callers treat that as denied.
     */
    @Transactional(readOnly = true)
    public Optional<ShareLink> resolveActive(String token) {
        if (token == null || token.length() < 16 || token.length() > 64
                || !token.matches("[A-Za-z0-9]+")) {
            return Optional.empty();
        }
        return shareRepo.findByTokenAndRevokedAtIsNull(token);
    }

    /** Re-validates a link by id — used to detect revocation on every request. */
    @Transactional(readOnly = true)
    public Optional<ShareLink> resolveActiveById(Long id) {
        if (id == null) return Optional.empty();
        return shareRepo.findById(id).filter(ShareLink::isActive);
    }

    /** Creates a fresh invite link for an event owned by the given user. */
    @Transactional
    public Optional<ShareLink> createLink(Long eventId, User owner) {
        Event event = eventOf(eventId);
        if (event == null || !event.getOwner().getId().equals(owner.getId())) {
            return Optional.empty();
        }
        ShareLink link = new ShareLink(event, owner);
        link.setToken(generateToken());
        return Optional.of(shareRepo.save(link));
    }

    /** Revokes a link (only within events owned by the user) and returns the event id. */
    @Transactional
    public Optional<Long> revokeLink(Long linkId, User owner) {
        ShareLink link = shareRepo.findById(linkId).orElse(null);
        if (link == null || !link.getEvent().getOwner().getId().equals(owner.getId())) {
            return Optional.empty();
        }
        link.setRevokedAt(LocalDateTime.now());
        shareRepo.save(link);
        return Optional.of(link.getEvent().getId());
    }

    private String generateToken() {
        StringBuilder sb = new StringBuilder(TOKEN_LENGTH);
        for (int i = 0; i < TOKEN_LENGTH; i++) {
            sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }

    private Event eventOf(Long eventId) {
        return eventRepo.findById(eventId).orElse(null);
    }
}
