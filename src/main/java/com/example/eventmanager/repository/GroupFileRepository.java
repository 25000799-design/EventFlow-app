package com.example.eventmanager.repository;

import com.example.eventmanager.model.GroupFile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface GroupFileRepository extends JpaRepository<GroupFile, Long> {
    List<GroupFile> findByGroupIdOrderByUploadedAtDesc(Long groupId);
}
