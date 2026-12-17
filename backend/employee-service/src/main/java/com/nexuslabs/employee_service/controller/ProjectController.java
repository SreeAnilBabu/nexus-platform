
package com.nexuslabs.employee_service.controller;

import com.nexuslabs.employee_service.dto.CreateProjectRequest;
import com.nexuslabs.employee_service.dto.ProjectResponse;
import com.nexuslabs.employee_service.dto.UpdateProjectRequest;
import com.nexuslabs.employee_service.service.ProjectService;
import jakarta.validation.Valid;
import com.nexuslabs.employee_service.dto.UpdateProjectStatusRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/projects")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    @PostMapping
    public ResponseEntity<ProjectResponse> createProject(
            @Valid @RequestBody CreateProjectRequest request) {

        ProjectResponse response = projectService.createProject(request);

        URI location = URI.create("/api/projects/" + response.id());

        return ResponseEntity
                .created(location)
                .body(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ProjectResponse> getProjectById(
            @PathVariable Long id) {

        ProjectResponse response = projectService.getProjectById(id);

        return ResponseEntity.ok(response);
    }

    @GetMapping
    public ResponseEntity<List<ProjectResponse>> getAllProjects() {

        List<ProjectResponse> projects = projectService.getAllProjects();

        return ResponseEntity.ok(projects);
    }

    @PutMapping("/{id}")
    public ResponseEntity<ProjectResponse> updateProject(
            @PathVariable Long id,
            @Valid @RequestBody UpdateProjectRequest request) {

        ProjectResponse response =
                projectService.updateProject(id, request);

        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<ProjectResponse> updateProjectStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateProjectStatusRequest request) {

        ProjectResponse response =
                projectService.updateProjectStatus(id, request);

        return ResponseEntity.ok(response);
    }

}
