package com.nexuslabs.employee_service.repository;

import com.nexuslabs.employee_service.entity.Project;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjectRepository
        extends JpaRepository<Project, Long> {

    boolean existsByProjectKeyIgnoreCase(String projectKey);
}