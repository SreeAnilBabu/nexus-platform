
package com.nexuslabs.employee_service.service;

import com.nexuslabs.employee_service.dto.CreateProjectRequest;
import com.nexuslabs.employee_service.dto.ProjectResponse;
import com.nexuslabs.employee_service.entity.Employee;
import com.nexuslabs.employee_service.entity.EmploymentStatus;
import com.nexuslabs.employee_service.entity.Project;
import com.nexuslabs.employee_service.entity.ProjectStatus;
import com.nexuslabs.employee_service.exception.DuplicateProjectKeyException;
import com.nexuslabs.employee_service.exception.EmployeeNotFoundException;
import com.nexuslabs.employee_service.exception.InvalidRequestParameterException;
import com.nexuslabs.employee_service.exception.ProjectNotFoundException;
import com.nexuslabs.employee_service.repository.EmployeeRepository;
import com.nexuslabs.employee_service.repository.ProjectRepository;
import com.nexuslabs.employee_service.dto.UpdateProjectRequest;
import com.nexuslabs.employee_service.dto.UpdateProjectStatusRequest;
import com.nexuslabs.employee_service.exception.InvalidProjectStatusTransitionException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ProjectServiceTest {

    private ProjectRepository projectRepository;
    private EmployeeRepository employeeRepository;
    private ProjectService projectService;

    private Employee owner;
    private CreateProjectRequest request;

    @BeforeEach
    void setUp() {
        projectRepository = mock(ProjectRepository.class);
        employeeRepository = mock(EmployeeRepository.class);

        projectService = new ProjectService(
                projectRepository, employeeRepository
        );

        owner = new Employee(
                "Alex", "Thomas", "alex@example.com"
        );

        request = new CreateProjectRequest();
        request.setProjectKey("NEXUS");
        request.setName("Nexus Platform");
        request.setDescription("Engineering platform");
        request.setOwnerId(1L);
        request.setStartDate(LocalDate.of(2026, 11, 1));
        request.setEndDate(LocalDate.of(2027, 3, 31));
    }

    @Test
    void shouldCreateProjectWithActiveOwner() {
        when(projectRepository.existsByProjectKeyIgnoreCase("NEXUS"))
                .thenReturn(false);

        when(employeeRepository.findById(1L))
                .thenReturn(Optional.of(owner));

        when(projectRepository.save(any(Project.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ProjectResponse response = projectService.createProject(request);

        assertEquals("NEXUS", response.projectKey());
        assertEquals("Nexus Platform", response.name());
        assertEquals(ProjectStatus.PLANNED, response.status());
        assertEquals(request.getStartDate(), response.startDate());

        verify(projectRepository).save(any(Project.class));
    }

    @Test
    void shouldRejectDuplicateProjectKey() {
        when(projectRepository.existsByProjectKeyIgnoreCase("NEXUS"))
                .thenReturn(true);

        assertThrows(
                DuplicateProjectKeyException.class,
                () -> projectService.createProject(request)
        );

        verifyNoInteractions(employeeRepository);
        verify(projectRepository, never()).save(any(Project.class));
    }

    @Test
    void shouldRejectNonexistentOwner() {
        when(employeeRepository.findById(1L))
                .thenReturn(Optional.empty());

        assertThrows(
                EmployeeNotFoundException.class,
                () -> projectService.createProject(request)
        );

        verify(projectRepository, never()).save(any(Project.class));
    }

    @Test
    void shouldRejectInactiveOwner() {
        owner.setEmploymentStatus(EmploymentStatus.RESIGNED);

        when(employeeRepository.findById(1L))
                .thenReturn(Optional.of(owner));

        assertThrows(
                InvalidRequestParameterException.class,
                () -> projectService.createProject(request)
        );

        verify(projectRepository, never()).save(any(Project.class));
    }

    @Test
    void shouldRejectEndDateBeforeStartDate() {
        request.setEndDate(LocalDate.of(2026, 10, 1));

        when(employeeRepository.findById(1L))
                .thenReturn(Optional.of(owner));

        assertThrows(
                InvalidRequestParameterException.class,
                () -> projectService.createProject(request)
        );

        verify(projectRepository, never()).save(any(Project.class));
    }

    @Test
    void shouldGetProjectById() {
        Project project = createProjectEntity();

        when(projectRepository.findById(5L))
                .thenReturn(Optional.of(project));

        ProjectResponse response = projectService.getProjectById(5L);

        assertEquals("NEXUS", response.projectKey());
        assertEquals(ProjectStatus.PLANNED, response.status());

        verify(projectRepository).findById(5L);
    }

    private UpdateProjectRequest createUpdateRequest() {
        UpdateProjectRequest updateRequest = new UpdateProjectRequest();

        updateRequest.setName("Nexus Enterprise Platform");
        updateRequest.setDescription("Updated engineering platform");
        updateRequest.setOwnerId(1L);
        updateRequest.setStartDate(LocalDate.of(2026, 11, 1));
        updateRequest.setEndDate(LocalDate.of(2027, 6, 30));

        return updateRequest;
    }


    @Test
    void shouldUpdateProjectSuccessfully() {
        Project project = createProjectEntity();
        UpdateProjectRequest updateRequest = createUpdateRequest();

        when(projectRepository.findById(5L))
                .thenReturn(Optional.of(project));

        when(employeeRepository.findById(1L))
                .thenReturn(Optional.of(owner));

        ProjectResponse response =
                projectService.updateProject(5L, updateRequest);

        assertEquals("Nexus Enterprise Platform", response.name());
        assertEquals("Updated engineering platform", response.description());
        assertEquals(LocalDate.of(2027, 6, 30), response.endDate());

        assertEquals("NEXUS", response.projectKey());
        assertEquals(ProjectStatus.PLANNED, response.status());

        assertSame(owner, project.getOwner());

        verify(projectRepository).findById(5L);
        verify(employeeRepository).findById(1L);

        // Dirty checking handles persistence in a real transaction.
        verify(projectRepository, never()).save(any(Project.class));
    }

    @Test
    void shouldRejectUpdateWhenProjectDoesNotExist() {
        UpdateProjectRequest updateRequest = createUpdateRequest();

        when(projectRepository.findById(999L))
                .thenReturn(Optional.empty());

        assertThrows(
                ProjectNotFoundException.class,
                () -> projectService.updateProject(999L, updateRequest)
        );

        verifyNoInteractions(employeeRepository);
    }

    @Test
    void shouldRejectUpdateWhenOwnerDoesNotExist() {
        Project project = createProjectEntity();
        UpdateProjectRequest updateRequest = createUpdateRequest();

        updateRequest.setOwnerId(999L);

        when(projectRepository.findById(5L))
                .thenReturn(Optional.of(project));

        when(employeeRepository.findById(999L))
                .thenReturn(Optional.empty());

        assertThrows(
                EmployeeNotFoundException.class,
                () -> projectService.updateProject(5L, updateRequest)
        );

        assertEquals("Nexus Platform", project.getName());
        assertSame(owner, project.getOwner());
    }

    @Test
    void shouldRejectUpdateWhenOwnerIsResigned() {
        Project project = createProjectEntity();
        UpdateProjectRequest updateRequest = createUpdateRequest();

        Employee resignedOwner = new Employee(
                "Resigned", "Employee", "resigned@example.com"
        );

        resignedOwner.setEmploymentStatus(EmploymentStatus.RESIGNED);

        when(projectRepository.findById(5L))
                .thenReturn(Optional.of(project));

        when(employeeRepository.findById(1L))
                .thenReturn(Optional.of(resignedOwner));

        assertThrows(
                InvalidRequestParameterException.class,
                () -> projectService.updateProject(5L, updateRequest)
        );

        assertSame(owner, project.getOwner());
        assertEquals("Nexus Platform", project.getName());
    }

    @Test
    void shouldRejectUpdateWhenEndDateIsBeforeStartDate() {
        Project project = createProjectEntity();
        UpdateProjectRequest updateRequest = createUpdateRequest();

        updateRequest.setEndDate(LocalDate.of(2026, 10, 1));

        when(projectRepository.findById(5L))
                .thenReturn(Optional.of(project));

        when(employeeRepository.findById(1L))
                .thenReturn(Optional.of(owner));

        assertThrows(
                InvalidRequestParameterException.class,
                () -> projectService.updateProject(5L, updateRequest)
        );

        assertEquals("Nexus Platform", project.getName());
        assertEquals(
                LocalDate.of(2027, 3, 31),
                project.getEndDate()
        );
    }

    @Test
    void shouldAllowClearingOptionalProjectFields() {
        Project project = createProjectEntity();
        UpdateProjectRequest updateRequest = createUpdateRequest();

        updateRequest.setDescription(null);
        updateRequest.setStartDate(null);
        updateRequest.setEndDate(null);

        when(projectRepository.findById(5L))
                .thenReturn(Optional.of(project));

        when(employeeRepository.findById(1L))
                .thenReturn(Optional.of(owner));

        ProjectResponse response =
                projectService.updateProject(5L, updateRequest);

        assertNull(response.description());
        assertNull(response.startDate());
        assertNull(response.endDate());

        assertEquals("NEXUS", response.projectKey());
        assertEquals(ProjectStatus.PLANNED, response.status());
    }


    @Test
    void shouldThrowExceptionWhenProjectNotFound() {
        when(projectRepository.findById(999L))
                .thenReturn(Optional.empty());

        assertThrows(
                ProjectNotFoundException.class,
                () -> projectService.getProjectById(999L)
        );
    }

    @Test
    void shouldListProjects() {
        when(projectRepository.findAll())
                .thenReturn(List.of(createProjectEntity()));

        List<ProjectResponse> result = projectService.getAllProjects();

        assertEquals(1, result.size());
        assertEquals("NEXUS", result.get(0).projectKey());

        verify(projectRepository).findAll();
    }

    @Test
    void shouldActivatePlannedProject() {
        Project project = createProjectEntity();

        when(projectRepository.findById(5L))
                .thenReturn(Optional.of(project));

        ProjectResponse response = projectService.updateProjectStatus(
                5L, new UpdateProjectStatusRequest(ProjectStatus.ACTIVE));

        assertEquals(ProjectStatus.ACTIVE, response.status());
        assertEquals(ProjectStatus.ACTIVE, project.getStatus());
        assertEquals("NEXUS", response.projectKey());

        verify(projectRepository, never()).save(any(Project.class));
    }

    @Test
    void shouldCancelPlannedProject() {
        Project project = createProjectEntity();

        when(projectRepository.findById(5L))
                .thenReturn(Optional.of(project));

        ProjectResponse response = projectService.updateProjectStatus(
                5L, new UpdateProjectStatusRequest(ProjectStatus.CANCELLED));

        assertEquals(ProjectStatus.CANCELLED, response.status());
    }

    @Test
    void shouldCompleteActiveProject() {
        Project project = createProjectEntity();
        project.setStatus(ProjectStatus.ACTIVE);

        when(projectRepository.findById(5L))
                .thenReturn(Optional.of(project));

        ProjectResponse response = projectService.updateProjectStatus(
                5L, new UpdateProjectStatusRequest(ProjectStatus.COMPLETED));

        assertEquals(ProjectStatus.COMPLETED, response.status());
    }

    @Test
    void shouldCancelActiveProject() {
        Project project = createProjectEntity();
        project.setStatus(ProjectStatus.ACTIVE);

        when(projectRepository.findById(5L))
                .thenReturn(Optional.of(project));

        ProjectResponse response = projectService.updateProjectStatus(
                5L, new UpdateProjectStatusRequest(ProjectStatus.CANCELLED));

        assertEquals(ProjectStatus.CANCELLED, response.status());
    }

    @Test
    void shouldRejectDirectPlannedToCompletedTransition() {
        Project project = createProjectEntity();

        when(projectRepository.findById(5L))
                .thenReturn(Optional.of(project));

        assertThrows(
                InvalidProjectStatusTransitionException.class,
                () -> projectService.updateProjectStatus(
                        5L,
                        new UpdateProjectStatusRequest(ProjectStatus.COMPLETED))
        );

        assertEquals(ProjectStatus.PLANNED, project.getStatus());
    }

    @Test
    void shouldRejectTransitionFromCompletedProject() {
        Project project = createProjectEntity();
        project.setStatus(ProjectStatus.COMPLETED);

        when(projectRepository.findById(5L))
                .thenReturn(Optional.of(project));

        assertThrows(
                InvalidProjectStatusTransitionException.class,
                () -> projectService.updateProjectStatus(
                        5L,
                        new UpdateProjectStatusRequest(ProjectStatus.ACTIVE))
        );

        assertEquals(ProjectStatus.COMPLETED, project.getStatus());
    }

    @Test
    void shouldRejectTransitionFromCancelledProject() {
        Project project = createProjectEntity();
        project.setStatus(ProjectStatus.CANCELLED);

        when(projectRepository.findById(5L))
                .thenReturn(Optional.of(project));

        assertThrows(
                InvalidProjectStatusTransitionException.class,
                () -> projectService.updateProjectStatus(
                        5L,
                        new UpdateProjectStatusRequest(ProjectStatus.PLANNED))
        );

        assertEquals(ProjectStatus.CANCELLED, project.getStatus());
    }

    @Test
    void shouldRejectTransitionToSameStatus() {
        Project project = createProjectEntity();

        when(projectRepository.findById(5L))
                .thenReturn(Optional.of(project));

        assertThrows(
                InvalidProjectStatusTransitionException.class,
                () -> projectService.updateProjectStatus(
                        5L,
                        new UpdateProjectStatusRequest(ProjectStatus.PLANNED))
        );
    }

    @Test
    void shouldRejectActivationWhenOwnerIsResigned() {
        Project project = createProjectEntity();
        owner.setEmploymentStatus(EmploymentStatus.RESIGNED);

        when(projectRepository.findById(5L))
                .thenReturn(Optional.of(project));

        assertThrows(
                InvalidRequestParameterException.class,
                () -> projectService.updateProjectStatus(
                        5L,
                        new UpdateProjectStatusRequest(ProjectStatus.ACTIVE))
        );

        assertEquals(ProjectStatus.PLANNED, project.getStatus());
    }

    @Test
    void shouldReturn404WhenProjectDoesNotExist() {
        when(projectRepository.findById(999L))
                .thenReturn(Optional.empty());

        assertThrows(
                ProjectNotFoundException.class,
                () -> projectService.updateProjectStatus(
                        999L,
                        new UpdateProjectStatusRequest(ProjectStatus.ACTIVE))
        );
    }

    private Project createProjectEntity() {
        return new Project(
                "NEXUS",
                "Nexus Platform",
                "Engineering platform",
                owner,
                LocalDate.of(2026, 11, 1),
                LocalDate.of(2027, 3, 31)
        );
    }
}
