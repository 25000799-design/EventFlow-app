package com.example.eventmanager.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * A Canva-style invite link for one event. Anyone holding the token may edit
 * that event without an account. Deleting the row revokes access everywhere,
 * because every request re-checks the link against the database.
 */
@Entity
@Table(name = "share_links",
       indexes = @Index(name = "idx_share_token", columnList = "token", unique = true))
public class ShareLink {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** URL-safe random token; the only secret a collaborator needs. */
    @Column(nullable = false, unique = true, length = 43)
    private String token = UUID.randomUUID().toString().replace("-", "");

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_id", nullable = false)
    private User createdBy;

    private LocalDateTime createdAt = LocalDateTime.now();

    private LocalDateTime revokedAt;

    public ShareLink() {}

    public ShareLink(Event event, User createdBy) {
        this.event = event;
        this.createdBy = createdBy;
    }

    /** True only while the link exists and has never been revoked. */
    @Transient
    public boolean isActive() { return revokedAt == null; }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }

    public Event getEvent() { return event; }
    public void setEvent(Event event) { this.event = event; }

    public User getCreatedBy() { return createdBy; }
    public void setCreatedBy(User createdBy) { this.createdBy = createdBy; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getRevokedAt() { return revokedAt; }
    public void setRevokedAt(LocalDateTime revokedAt) { this.revokedAt = revokedAt; }
}
