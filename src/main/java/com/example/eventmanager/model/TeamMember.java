package com.example.eventmanager.model;

import jakarta.persistence.*;

@Entity
public class TeamMember {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    private String role;   // e.g. Coordinator, Member

    private String contact;

    /** Short label shown on task avatars (defaults to first 2 letters of name). */
    private String nickname;

    /** Avatar colour key: one of c1..c5 (chosen when the member is added). */
    private String color;

    @ManyToOne(optional = false)
    @JoinColumn(name = "group_id")
    private GroupDivision group;

    public TeamMember() {}

    public TeamMember(String name, String role) {
        this.name = name;
        this.role = role;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }

    public String getContact() { return contact; }
    public void setContact(String contact) { this.contact = contact; }

    public String getNickname() { return nickname; }
    public void setNickname(String nickname) { this.nickname = nickname; }

    public String getColor() { return color; }
    public void setColor(String color) { this.color = color; }

    public GroupDivision getGroup() { return group; }
    public void setGroup(GroupDivision group) { this.group = group; }

    /** Two-letter label for avatars: nickname if set, else initials of name. */
    public String initials() {
        if (nickname != null && !nickname.isBlank()) {
            String n = nickname.trim();
            return n.substring(0, Math.min(2, n.length())).toUpperCase();
        }
        if (name != null && name.length() >= 2) return name.substring(0, 2).toUpperCase();
        return name == null ? "??" : name.toUpperCase();
    }

    /** CSS avatar class: chosen colour, else deterministic fallback from name hash. */
    public String colorClass() {
        if (color != null && color.matches("c[1-5]")) return color;
        int h = (name == null ? 0 : Math.abs(name.hashCode())) % 5;
        return "c" + (h + 1);
    }
}
