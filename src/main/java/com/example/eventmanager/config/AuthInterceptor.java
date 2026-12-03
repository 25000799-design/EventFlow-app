package com.example.eventmanager.config;

import com.example.eventmanager.service.AccessService;
import com.example.eventmanager.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Guards every request server-side. Public paths: login, signup, static
 * assets, and the share-link entry point. Everything else requires either an
 * authenticated user or a share-link editor grant that covers the requested
 * event/group. Owner-only paths additionally require ownership.
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    /** id path variables to check: name -> whether owner role is required. */
    private static final Map<String, Boolean> ID_VARIABLES = Map.of(
            "id", Boolean.FALSE,          // /events/{id}** — editor OR owner
            "eventId", Boolean.FALSE,     // /events/{eventId}/groups — editor OR owner
            "groupId", Boolean.FALSE,     // /groups/{groupId}/tasks etc.
            "linkId", Boolean.TRUE,       // share-link management — owner only
            "memberId", Boolean.FALSE,
            "taskId", Boolean.FALSE,
            "scopeId", Boolean.FALSE,
            "fileId", Boolean.FALSE
    );

    private static final Pattern PUBLIC_POST = Pattern.compile("^/(login|logout|signup)$");
    private static final Pattern SHARE_PATH = Pattern.compile("^/share/([A-Za-z0-9]+)$");

    private final AuthService auth;
    private final AccessService access;

    public AuthInterceptor(AuthService auth, AccessService access) {
        this.auth = auth;
        this.access = access;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response,
                             Object handler) throws Exception {
        String path = request.getRequestURI();
        String method = request.getMethod();

        // Always public
        if (path.startsWith("/css/") || path.startsWith("/js/")
                || path.startsWith("/h2-console") || path.startsWith("/error")
                || path.startsWith("/invite/") || path.startsWith("/share/")
                || PUBLIC_POST.matcher(path).matches()) {
            return true;
        }

        // Requires an authenticated user OR a share-link editor grant.
        // Guests without a grant are sent to the invite/login page.
        jakarta.servlet.http.HttpSession session = request.getSession(false);
        boolean hasGrant = session != null
                && session.getAttribute(AccessService.SESSION_SHARE_EVENT_ID) != null;
        if (auth.currentUser(request).isEmpty() && !hasGrant) {
            response.sendRedirect("/login");
            return false;
        }

        // Share-link entry point: GET shows join page, POST grants access.
        Matcher share = SHARE_PATH.matcher(path);
        if (share.matches()) {
            if (method.equals("GET") || method.equals("POST")) return true;
            response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
            return false;
        }

        // Owner-only event management (create new event)
        if (path.equals("/events") && method.equals("POST")) {
            return true; // ownership assigned server-side at creation
        }

        // Per-resource checks from path variables (Spring stores them in the
        // URI_TEMPLATE_VARIABLES_ATTRIBUTE map for @PathVariable routes).
        @SuppressWarnings("unchecked")
        Map<String, String> pathVars = (Map<String, String>) request
                .getAttribute(org.springframework.web.servlet.HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        for (Map.Entry<String, Boolean> entry : ID_VARIABLES.entrySet()) {
            String raw = pathVars != null ? pathVars.get(entry.getKey()) : null;
            if (raw == null) raw = request.getParameter(entry.getKey());
            if (raw == null) continue;
            Long id;
            try {
                id = Long.parseLong(raw);
            } catch (NumberFormatException e) {
                continue;
            }
            // Child-entity routes (/tasks/{id}, /members/{id}, /scopes/{id},
            // /files/{id}) carry the CHILD id in the "id" variable — resolve
            // the child's parent group and check group access. The entity
            // name is recoverable from the path prefix.
            boolean childRoute = false;
            if (entry.getKey().equals("id")) {
                if (path.startsWith("/tasks/")) { childRoute = true; if (!access.canAccessTask(id, request)) { deny(response, id); return false; } }
                else if (path.startsWith("/members/")) { childRoute = true; if (!access.canAccessMember(id, request)) { deny(response, id); return false; } }
                else if (path.startsWith("/scopes/")) { childRoute = true; if (!access.canAccessScope(id, request)) { deny(response, id); return false; } }
                else if (path.startsWith("/files/")) { childRoute = true; if (!access.canAccessFile(id, request)) { deny(response, id); return false; } }
                if (childRoute) continue;
            }
            boolean ownerRequired = entry.getValue();
            boolean allowed = ownerRequired
                    ? (path.contains("/events/") && entry.getKey().equals("id")
                        ? access.isOwnerOfEvent(id, request)
                        : access.isOwnerOfGroup(id, request))
                    : (path.contains("/groups/") || entry.getKey().equals("groupId")
                        || entry.getKey().equals("memberId") || entry.getKey().equals("taskId")
                        || entry.getKey().equals("scopeId") || entry.getKey().equals("fileId")
                        ? access.canAccessGroup(id, request)
                        : access.canAccessEvent(id, request));
            if (!allowed) {
                deny(response, id);
                return false;
            }
        }
        return true;
    }

    private void deny(HttpServletResponse response, Long id) throws Exception {
        response.sendRedirect("/?denied=" + id);
    }
}
