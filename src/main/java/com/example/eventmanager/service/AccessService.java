package com.example.eventmanager.service;

import com.example.eventmanager.model.Event;
import com.example.eventmanager.model.GroupDivision;
import com.example.eventmanager.model.GroupFile;
import com.example.eventmanager.model.JobScope;
import com.example.eventmanager.model.ShareLink;
import com.example.eventmanager.model.Task;
import com.example.eventmanager.model.TeamMember;
import com.example.eventmanager.model.User;
import com.example.eventmanager.repository.EventRepository;
import com.example.eventmanager.repository.GroupDivisionRepository;
import com.example.eventmanager.repository.GroupFileRepository;
import com.example.eventmanager.repository.JobScopeRepository;
import com.example.eventmanager.repository.TaskRepository;
import com.example.eventmanager.repository.TeamMemberRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Service;

/**
 * Single source of truth for "who may touch what". Two access kinds:
 * OWNER (authenticated user who created the event) and EDITOR (anyone whose
 * session carries a valid, non-revoked share-link grant for that event).
 * The interceptor calls this for every page request; controllers also re-check
 * before every mutation, so authorization never depends on the frontend.
 */
@Service
public class AccessService {

    public static final String SESSION_SHARE_EVENT_ID = "sharedEventId";
    public static final String SESSION_SHARE_LINK_ID = "sharedLinkId";
    /** Temporary, session-only display name chosen by a guest editor. */
    public static final String SESSION_GUEST_NAME = "guestName";

    private final EventRepository eventRepo;
    private final GroupDivisionRepository groupRepo;
    private final ShareLinkService shareLinks;
    private final AuthService auth;
    private final TaskRepository taskRepo;
    private final TeamMemberRepository memberRepo;
    private final JobScopeRepository scopeRepo;
    private final GroupFileRepository fileRepo;

    public AccessService(EventRepository eventRepo, GroupDivisionRepository groupRepo,
                         ShareLinkService shareLinks, AuthService auth,
                         TaskRepository taskRepo, TeamMemberRepository memberRepo,
                         JobScopeRepository scopeRepo, GroupFileRepository fileRepo) {
        this.eventRepo = eventRepo;
        this.groupRepo = groupRepo;
        this.shareLinks = shareLinks;
        this.auth = auth;
        this.taskRepo = taskRepo;
        this.memberRepo = memberRepo;
        this.scopeRepo = scopeRepo;
        this.fileRepo = fileRepo;
    }

    public enum Role { OWNER, EDITOR, NONE }

    /** Role of the current request's user (or share-link guest) for an event. */
    public Role roleForEvent(Long eventId, HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        User user = auth.currentUser(session).orElse(null);
        Event event = eventRepo.findById(eventId).orElse(null);
        if (event == null) return Role.NONE;
        if (user != null && event.getOwner() != null && event.getOwner().getId().equals(user.getId())) {
            return Role.OWNER;
        }
        if (session != null && eventId.equals(session.getAttribute(SESSION_SHARE_EVENT_ID))) {
            // Session grant must still map to a live link; a revoked link is
            // rejected here even if the browser keeps the old session.
            Long linkId = (Long) session.getAttribute(SESSION_SHARE_LINK_ID);
            java.util.Optional<ShareLink> link = shareLinks.resolveActiveById(linkId);
            if (link.isPresent() && link.get().getEvent().getId().equals(eventId)) {
                return Role.EDITOR;
            }
        }
        return Role.NONE;
    }

    /** Role for the group's parent event; NONE if the group doesn't exist. */
    public Role roleForGroup(Long groupId, HttpServletRequest request) {
        GroupDivision group = groupRepo.findById(groupId).orElse(null);
        if (group == null || group.getEvent() == null) return Role.NONE;
        return roleForEvent(group.getEvent().getId(), request);
    }

    /** True when the current request may view/edit this event. */
    public boolean canAccessEvent(Long eventId, HttpServletRequest request) {
        return roleForEvent(eventId, request) != Role.NONE;
    }

    public boolean canAccessGroup(Long groupId, HttpServletRequest request) {
        return roleForGroup(groupId, request) != Role.NONE;
    }

    // ---------- Child-entity access (resolve the parent group, then check) ----------

    public boolean canAccessTask(Long taskId, HttpServletRequest request) {
        Task t = taskRepo.findById(taskId).orElse(null);
        return t != null && t.getGroup() != null && roleForGroup(t.getGroup().getId(), request) != Role.NONE;
    }

    public boolean canAccessMember(Long memberId, HttpServletRequest request) {
        TeamMember m = memberRepo.findById(memberId).orElse(null);
        return m != null && m.getGroup() != null && roleForGroup(m.getGroup().getId(), request) != Role.NONE;
    }

    public boolean canAccessScope(Long scopeId, HttpServletRequest request) {
        JobScope s = scopeRepo.findById(scopeId).orElse(null);
        return s != null && s.getGroup() != null && roleForGroup(s.getGroup().getId(), request) != Role.NONE;
    }

    public boolean canAccessFile(Long fileId, HttpServletRequest request) {
        GroupFile f = fileRepo.findById(fileId).orElse(null);
        return f != null && f.getGroup() != null && roleForGroup(f.getGroup().getId(), request) != Role.NONE;
    }

    /** Owner-only check (create/edit/delete events, manage share links). */
    public boolean isOwnerOfEvent(Long eventId, HttpServletRequest request) {
        return roleForEvent(eventId, request) == Role.OWNER;
    }

    public boolean isOwnerOfGroup(Long groupId, HttpServletRequest request) {
        return roleForGroup(groupId, request) == Role.OWNER;
    }

    // ---------- Share-link guest sessions ----------

    /**
     * Grants editor access to one event via a valid token. The grant is
     * stored as (linkId, eventId); every later request re-validates the link
     * against the database, so revoking it cuts access immediately.
     */
    public boolean grantFromToken(String token, HttpServletRequest request) {
        return shareLinks.resolveActive(token).map(link -> {
            HttpSession session = request.getSession(true);
            session.setAttribute(SESSION_SHARE_LINK_ID, link.getId());
            session.setAttribute(SESSION_SHARE_EVENT_ID, link.getEvent().getId());
            return true;
        }).orElse(false);
    }

    /** Guest editors may set a temporary display name (session-only, never persisted). */
    public void setGuestName(String name, HttpServletRequest request) {
        if (name == null || name.isBlank()) return;
        String clean = name.trim();
        if (clean.length() > 40) clean = clean.substring(0, 40);
        HttpSession session = request.getSession(false);
        if (session != null) session.setAttribute(SESSION_GUEST_NAME, clean);
    }

    /** The guest's temporary display name, or empty when not set. */
    public String guestName(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) return null;
        Object name = session.getAttribute(SESSION_GUEST_NAME);
        return name == null ? null : name.toString();
    }
}
