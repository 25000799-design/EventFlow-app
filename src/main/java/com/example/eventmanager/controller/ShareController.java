package com.example.eventmanager.controller;

import com.example.eventmanager.model.ShareLink;
import com.example.eventmanager.service.AccessService;
import com.example.eventmanager.service.ShareLinkService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Canva-style invite flow: a person opens /invite/{token}, sees which event
 * they were invited to, and joins with one click — no account needed. The
 * grant is stored in their session and re-validated against the database on
 * every later request, so revoking the link cuts access immediately.
 */
@Controller
public class ShareController {

    private final ShareLinkService shareLinks;
    private final AccessService access;

    public ShareController(ShareLinkService shareLinks, AccessService access) {
        this.shareLinks = shareLinks;
        this.access = access;
    }

    @GetMapping({"/invite/{token}", "/share/{token}"})
    public String joinPage(@PathVariable String token, HttpServletRequest request, Model model) {
        var linkOpt = shareLinks.resolveActive(token);
        if (linkOpt.isEmpty()) {
            model.addAttribute("invalid", true);
            return "invite";
        }
        ShareLink link = linkOpt.get();
        // Already granted in this session (or the owner opening their own link)? Go straight in.
        if (access.canAccessEvent(link.getEvent().getId(), request)) {
            return "redirect:/events/" + link.getEvent().getId();
        }
        model.addAttribute("link", link);
        model.addAttribute("token", token);
        return "invite";
    }

    @PostMapping("/invite/{token}/join")
    public String join(@PathVariable String token,
                       @RequestParam(required = false) String guestName,
                       HttpServletRequest request, RedirectAttributes ra) {
        if (!access.grantFromToken(token, request)) {
            ra.addFlashAttribute("error", "This sharing link is invalid or has been revoked by the event owner.");
            return "redirect:/invite/" + token;
        }
        access.setGuestName(guestName, request);
        var link = shareLinks.resolveActive(token).orElseThrow();
        return "redirect:/events/" + link.getEvent().getId();
    }
}
