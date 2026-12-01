package com.example.eventmanager.repository;

import com.example.eventmanager.model.JobScope;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface JobScopeRepository extends JpaRepository<JobScope, Long> {
    List<JobScope> findByGroupIdOrderByCompletedAscIdAsc(Long groupId);
}
