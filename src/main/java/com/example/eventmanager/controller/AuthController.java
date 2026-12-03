package com.example.eventmanager.controller;

import com.example.eventmanager.model.User;
import com.example.eventmanager.repository.UserRepository;
import com.example.eventmanager.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Optional;

/** Login, signup, and logout. */
@Controller
public class AuthController {

    private final AuthService auth;
    private final UserRepository userRepo;

    public AuthController(AuthService auth, UserRepository userRepo) {
        this.auth = auth;
        this.userRepo = userRepo;
    }

    @GetMapping("/login")
    public String loginPage(HttpServletRequest request, Model model) {
        // Already signed in? Go straight to the dashboard.
        if (auth.currentUser(request).isPresent()) return "redirect:/";
        // The flash "error" attribute from a failed login is already merged
        // into the model by Spring — adding it again here would overwrite the
        // message with a boolean (the old "true" bug).
        return "login";
    }

    @PostMapping("/login")
    public String doLogin(@RequestParam(required = false) String email,
                          @RequestParam(required = false) String password,
                          HttpServletRequest request,
                          RedirectAttributes ra) {
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            ra.addFlashAttribute("error", "Please enter both your email and password.");
            return "redirect:/login";
        }
        // Help people who never registered: point them at signup instead of a bare failure.
        if (!userRepo.existsByEmailIgnoreCase(email.trim())) {
            ra.addFlashAttribute("error", "Account not found. Please sign up to create an account.");
            ra.addFlashAttribute("noAccount", true);
            return "redirect:/login";
        }
        Optional<User> user = auth.login(email, password, request.getSession(false) != null
                ? request.getSession(false) : request.getSession(true));
        if (user.isEmpty()) {
            ra.addFlashAttribute("error", "Incorrect email or password. Please try again.");
            return "redirect:/login";
        }
        return "redirect:/";
    }

    @GetMapping("/signup")
    public String signupPage(HttpServletRequest request) {
        if (auth.currentUser(request).isPresent()) return "redirect:/";
        return "signup";
    }

    @PostMapping("/signup")
    public String doSignup(@RequestParam(required = false) String username,
                           @RequestParam(required = false) String email,
                           @RequestParam(required = false) String password,
                           @RequestParam(required = false) String confirm,
                           RedirectAttributes ra) {
        if (username == null || username.isBlank() || !username.matches("^[A-Za-z0-9._-]{3,40}$")) {
            ra.addFlashAttribute("error", "Username must be 3–40 characters (letters, numbers, dots, dashes or underscores).");
            ra.addFlashAttribute("prevEmail", email);
            ra.addFlashAttribute("prevUsername", username);
            return "redirect:/signup";
        }
        if (userRepo.existsByUsernameIgnoreCase(username.trim())) {
            ra.addFlashAttribute("error", "That username is already taken. Please choose another one.");
            ra.addFlashAttribute("prevEmail", email);
            ra.addFlashAttribute("prevUsername", username);
            return "redirect:/signup";
        }
        if (email == null || !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            ra.addFlashAttribute("error", "Please enter a valid email address.");
            ra.addFlashAttribute("prevEmail", email);
            ra.addFlashAttribute("prevUsername", username);
            return "redirect:/signup";
        }
        if (password == null || password.length() < 8) {
            ra.addFlashAttribute("error", "Password must be at least 8 characters long.");
            ra.addFlashAttribute("prevEmail", email);
            ra.addFlashAttribute("prevUsername", username);
            return "redirect:/signup";
        }
        if (!password.equals(confirm)) {
            ra.addFlashAttribute("error", "Passwords do not match.");
            ra.addFlashAttribute("prevEmail", email);
            ra.addFlashAttribute("prevUsername", username);
            return "redirect:/signup";
        }
        if (userRepo.existsByEmailIgnoreCase(email.trim())) {
            ra.addFlashAttribute("error", "An account with this email already exists. Try logging in.");
            ra.addFlashAttribute("prevEmail", email);
            ra.addFlashAttribute("prevUsername", username);
            return "redirect:/signup";
        }
        User user = auth.register(email, username.trim(), password);
        return "redirect:/login?created=" + java.net.URLEncoder.encode(user.getEmail(),
                java.nio.charset.StandardCharsets.UTF_8);
    }

    @PostMapping("/logout")
    public String doLogout(HttpServletRequest request) {
        auth.logout(request.getSession(false));
        return "redirect:/login";
    }
}
