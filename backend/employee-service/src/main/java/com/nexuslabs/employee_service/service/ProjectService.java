package com.nexuslabs.employee_service.service;

import com.nexuslabs.employee_service.dto.CreateProjectRequest;
import com.nexuslabs.employee_service.dto.ProjectResponse;
import com.nexuslabs.employee_service.dto.UpdateProjectRequest;
import com.nexuslabs.employee_service.entity.Employee;
import com.nexuslabs.employee_service.entity.EmploymentStatus;
import com.nexuslabs.employee_service.entity.Project;
import com.nexuslabs.employee_service.exception.DuplicateProjectKeyException;
import com.nexuslabs.employee_service.exception.EmployeeNotFoundException;
import com.nexuslabs.employee_service.exception.InvalidRequestParameterException;
import com.nexuslabs.employee_service.exception.ProjectNotFoundException;
import com.nexuslabs.employee_service.repository.EmployeeRepository;
import com.nexuslabs.employee_service.repository.ProjectRepository;
import com.nexuslabs.employee_service.dto.UpdateProjectStatusRequest;
import com.nexuslabs.employee_service.entity.ProjectStatus;
import com.nexuslabs.employee_service.exception.InvalidProjectStatusTransitionException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final EmployeeRepository employeeRepository;

    public ProjectService(
            ProjectRepository projectRepository,
            EmployeeRepository employeeRepository) {

        this.projectRepository = projectRepository;
        this.employeeRepository = employeeRepository;
    }

    @Transactional
    public ProjectResponse createProject(CreateProjectRequest request) {

        if (projectRepository.existsByProjectKeyIgnoreCase(
                request.getProjectKey())) {

            throw new DuplicateProjectKeyException(
                    request.getProjectKey());
        }

        Employee owner = employeeRepository.findById(
                        request.getOwnerId())
                .orElseThrow(() ->
                        new EmployeeNotFoundException(request.getOwnerId()));

        if (owner.getEmploymentStatus() != EmploymentStatus.ACTIVE) {
            throw new InvalidRequestParameterException(
                    "Only ACTIVE employees can own new projects");
        }

        validateProjectDates(
                request.getStartDate(),
                request.getEndDate());

        Project project = new Project(
                request.getProjectKey(),
                request.getName(),
                request.getDescription(),
                owner,
                request.getStartDate(),
                request.getEndDate()
        );

        Project savedProject = projectRepository.save(project);

        return mapToResponse(savedProject);
    }

    @Transactional(readOnly = true)
    public ProjectResponse getProjectById(Long id) {

        Project project = projectRepository.findById(id)
                .orElseThrow(() -> new ProjectNotFoundException(id));

        return mapToResponse(project);
    }

    @Transactional(readOnly = true)
    public List<ProjectResponse> getAllProjects() {

        return projectRepository.findAll()
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    private void validateProjectDates(
            LocalDate startDate,
            LocalDate endDate) {

        if (startDate != null
                && endDate != null
                && endDate.isBefore(startDate)) {

            throw new InvalidRequestParameterException(
                    "Project end date cannot be before start date");
        }
    }

    @Transactional
    public ProjectResponse updateProject(
            Long projectId,
            UpdateProjectRequest request) {

        // 1. Find the existing project
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() ->
                        new ProjectNotFoundException(projectId));

        // 2. Find the requested owner
        Employee owner = employeeRepository.findById(request.getOwnerId())
                .orElseThrow(() ->
                        new EmployeeNotFoundException(request.getOwnerId()));

        // 3. Validate owner employment status
        if (owner.getEmploymentStatus() != EmploymentStatus.ACTIVE) {
            throw new InvalidRequestParameterException(
                    "Only ACTIVE employees can own projects");
        }

        // 4. Validate project dates
        validateProjectDates(
                request.getStartDate(),
                request.getEndDate()
        );

        // 5. Update the existing managed entity
        project.setName(request.getName());
        project.setDescription(request.getDescription());
        project.setOwner(owner);
        project.setStartDate(request.getStartDate());
        project.setEndDate(request.getEndDate());

        // 6. Return the updated response
        return mapToResponse(project);
    }

    @Transactional
    public ProjectResponse updateProjectStatus(
            Long projectId,
            UpdateProjectStatusRequest request) {

        Project project = projectRepository.findById(projectId)
                .orElseThrow(() ->
                        new ProjectNotFoundException(projectId));

        ProjectStatus currentStatus = project.getStatus();
        ProjectStatus requestedStatus = request.status();

        if (!isValidStatusTransition(currentStatus, requestedStatus)) {
            throw new InvalidProjectStatusTransitionException(
                    currentStatus, requestedStatus);
        }

        // An ACTIVE project must have an ACTIVE owner.
        if (requestedStatus == ProjectStatus.ACTIVE
                && project.getOwner().getEmploymentStatus()
                != EmploymentStatus.ACTIVE) {

            throw new InvalidRequestParameterException(
                    "Only projects with an ACTIVE employee owner can be activated");
        }

        project.setStatus(requestedStatus);

        return mapToResponse(project);
    }

    private boolean isValidStatusTransition(
            ProjectStatus currentStatus,
            ProjectStatus requestedStatus) {

        return switch (currentStatus) {
            case PLANNED ->
                    requestedStatus == ProjectStatus.ACTIVE
                            || requestedStatus == ProjectStatus.CANCELLED;

            case ACTIVE ->
                    requestedStatus == ProjectStatus.COMPLETED
                            || requestedStatus == ProjectStatus.CANCELLED;

            case COMPLETED, CANCELLED -> false;
        };
    }

    private ProjectResponse mapToResponse(Project project) {

        return new ProjectResponse(
                project.getId(),
                project.getProjectKey(),
                project.getName(),
                project.getDescription(),
                project.getOwner().getId(),
                project.getStatus(),
                project.getStartDate(),
                project.getEndDate()
        );
    }
}