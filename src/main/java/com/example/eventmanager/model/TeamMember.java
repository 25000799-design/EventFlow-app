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

    public GroupDivision getGroup() { return group; }
    public void setGroup(GroupDivision group) { this.group = group; }
}
