package com.nexuslabs.employee_service.dto;

import com.nexuslabs.employee_service.entity.ProjectStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateProjectStatusRequest(

        @NotNull(message = "Project status is required")
        ProjectStatus status

) {
}
