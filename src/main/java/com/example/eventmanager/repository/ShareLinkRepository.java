package com.example.eventmanager.repository;

import com.example.eventmanager.model.Event;
import com.example.eventmanager.model.ShareLink;
import com.example.eventmanager.model.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ShareLinkRepository extends JpaRepository<ShareLink, Long> {

    /** The single active lookup path: token must exist and not be revoked. */
    Optional<ShareLink> findByTokenAndRevokedAtIsNull(String token);

    List<ShareLink> findByEventOwnerOrderByCreatedAtDesc(User owner);

    Optional<ShareLink> findFirstByEventIdAndRevokedAtIsNullOrderByIdDesc(Long eventId);

    void deleteByEventId(Long eventId);
}
