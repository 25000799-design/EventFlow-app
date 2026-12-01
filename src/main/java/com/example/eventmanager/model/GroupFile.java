package com.example.eventmanager.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
public class GroupFile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Display name chosen by the user (sanitized). */
    @Column(nullable = false)
    private String displayName;

    /** Original upload filename. */
    private String originalFileName;

    /** Stored filename on disk (uuid-prefixed). */
    @Column(nullable = false, unique = true)
    private String storedFileName;

    private String fileType;

    private long fileSize;

    private String category = "Other Documents";

    private String uploadedBy = "Admin";

    private LocalDateTime uploadedAt = LocalDateTime.now();

    @ManyToOne(optional = false)
    @JoinColumn(name = "group_id")
    private GroupDivision group;

    public GroupFile() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }

    public String getOriginalFileName() { return originalFileName; }
    public void setOriginalFileName(String originalFileName) { this.originalFileName = originalFileName; }

    public String getStoredFileName() { return storedFileName; }
    public void setStoredFileName(String storedFileName) { this.storedFileName = storedFileName; }

    public String getFileType() { return fileType; }
    public void setFileType(String fileType) { this.fileType = fileType; }

    public long getFileSize() { return fileSize; }
    public void setFileSize(long fileSize) { this.fileSize = fileSize; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public String getUploadedBy() { return uploadedBy; }
    public void setUploadedBy(String uploadedBy) { this.uploadedBy = uploadedBy; }

    public LocalDateTime getUploadedAt() { return uploadedAt; }
    public void setUploadedAt(LocalDateTime uploadedAt) { this.uploadedAt = uploadedAt; }

    public GroupDivision getGroup() { return group; }
    public void setGroup(GroupDivision group) { this.group = group; }

    public boolean isPreviewable() {
        if (fileType == null) return false;
        return fileType.startsWith("image/");
    }
}
