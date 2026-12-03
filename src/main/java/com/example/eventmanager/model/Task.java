package com.example.eventmanager.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
public class Task {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    @Column(length = 1000)
    private String description;

    private String attachmentName;   // optional attachment link/name

    @ManyToOne
    @JoinColumn(name = "assignee_id")
    private TeamMember assignee;

    @Enumerated(EnumType.STRING)
    private Priority priority;

    @Enumerated(EnumType.STRING)
    private Status status;

    private LocalDateTime dueDateTime;

    private LocalDateTime startDateTime;

    /** Date the task was marked complete (set/cleared with the status). */
    private LocalDate completedAt;

    @ManyToOne(optional = false)
    @JoinColumn(name = "group_id")
    private GroupDivision group;

    public enum Priority { LOW, MEDIUM, HIGH }
    public enum Status { TODO, IN_PROGRESS, DONE }

    public Task() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getAttachmentName() { return attachmentName; }
    public void setAttachmentName(String attachmentName) { this.attachmentName = attachmentName; }

    public TeamMember getAssignee() { return assignee; }
    public void setAssignee(TeamMember assignee) { this.assignee = assignee; }

    public Priority getPriority() { return priority; }
    public void setPriority(Priority priority) { this.priority = priority; }

    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }

    public LocalDateTime getDueDateTime() { return dueDateTime; }
    public void setDueDateTime(LocalDateTime dueDateTime) { this.dueDateTime = dueDateTime; }

    public LocalDateTime getStartDateTime() { return startDateTime; }
    public void setStartDateTime(LocalDateTime startDateTime) { this.startDateTime = startDateTime; }

    public LocalDate getCompletedAt() { return completedAt; }
    public void setCompletedAt(LocalDate completedAt) { this.completedAt = completedAt; }

    public GroupDivision getGroup() { return group; }
    public void setGroup(GroupDivision group) { this.group = group; }

    public Event getEvent() { return group != null ? group.getEvent() : null; }

    public boolean isOverdue() {
        return dueDateTime != null
                && status != Status.DONE
                && dueDateTime.isBefore(LocalDateTime.now());
    }

    public boolean isDueSoon() {
        LocalDateTime now = LocalDateTime.now();
        return dueDateTime != null
                && status != Status.DONE
                && !dueDateTime.isBefore(now)
                && dueDateTime.isBefore(now.plusHours(24));
    }

    /** Sort rank: overdue high first, then high, medium, low. */
    public int importanceRank() {
        int p = switch (priority) {
            case HIGH -> 0;
            case MEDIUM -> 1;
            case LOW -> 2;
        };
        return (isOverdue() ? 0 : 10) + p;
    }

    /** Chart start: explicit start date if set, otherwise the due date (point bar). */
    public LocalDateTime chartStart() {
        if (startDateTime != null) return startDateTime;
        if (dueDateTime != null) return dueDateTime;
        return null;
    }
}
