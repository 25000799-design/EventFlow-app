package com.example.eventmanager.repository;

import com.example.eventmanager.model.GroupDivision;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface GroupDivisionRepository extends JpaRepository<GroupDivision, Long> {
    List<GroupDivision> findByEventIdOrderByNameAsc(Long eventId);
}
