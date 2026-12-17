package com.nexuslabs.employee_service.dto;

import com.nexuslabs.employee_service.entity.ProjectStatus;

import java.time.LocalDate;

public record ProjectResponse(
        Long id,
        String projectKey,
        String name,
        String description,
        Long ownerId,
        ProjectStatus status,
        LocalDate startDate,
        LocalDate endDate
) {
}