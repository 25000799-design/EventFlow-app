package com.example.eventmanager.model;

import jakarta.persistence.*;

@Entity
public class JobScope {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 1000)
    private String description;

    private boolean completed = false;

    @ManyToOne
    @JoinColumn(name = "assignee_id")
    private TeamMember assignee;

    @ManyToOne(optional = false)
    @JoinColumn(name = "group_id")
    private GroupDivision group;

    public JobScope() {}

    public JobScope(String description) { this.description = description; }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public boolean isCompleted() { return completed; }
    public void setCompleted(boolean completed) { this.completed = completed; }

    public TeamMember getAssignee() { return assignee; }
    public void setAssignee(TeamMember assignee) { this.assignee = assignee; }

    public GroupDivision getGroup() { return group; }
    public void setGroup(GroupDivision group) { this.group = group; }
}
