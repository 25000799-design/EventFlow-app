package com.example.eventmanager.repository;

import com.example.eventmanager.model.Task;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TaskRepository extends JpaRepository<Task, Long> {
    List<Task> findByGroupId(Long groupId);

    List<Task> findByGroupEventIdOrderByDueDateTimeAsc(Long eventId);

    List<Task> findByGroupEventId(Long eventId);
}
