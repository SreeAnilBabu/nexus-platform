
package com.nexuslabs.employee_service.controller;

import com.nexuslabs.employee_service.dto.ProjectResponse;
import com.nexuslabs.employee_service.entity.ProjectStatus;
import com.nexuslabs.employee_service.service.ProjectService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ProjectController.class)
class ProjectControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProjectService projectService;

    private ProjectResponse sampleResponse() {
        return new ProjectResponse(
                5L,
                "NEXUS",
                "Nexus Platform",
                "Engineering platform",
                1L,
                ProjectStatus.PLANNED,
                LocalDate.of(2026, 11, 1),
                LocalDate.of(2027, 3, 31)
        );
    }

    @Test
    void shouldCreateProjectAndReturn201() throws Exception {
        when(projectService.createProject(any()))
                .thenReturn(sampleResponse());

        String json = """
                {
                  "projectKey": "NEXUS",
                  "name": "Nexus Platform",
                  "description": "Engineering platform",
                  "ownerId": 1,
                  "startDate": "2026-11-01",
                  "endDate": "2027-03-31"
                }
                """;

        mockMvc.perform(
                        post("/api/projects")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json)
                )
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/projects/5"))
                .andExpect(jsonPath("$.projectKey").value("NEXUS"))
                .andExpect(jsonPath("$.status").value("PLANNED"))
                .andExpect(jsonPath("$.ownerId").value(1));

        verify(projectService).createProject(any());
    }

    @Test
    void shouldGetProjectById() throws Exception {
        when(projectService.getProjectById(5L))
                .thenReturn(sampleResponse());

        mockMvc.perform(get("/api/projects/5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.name").value("Nexus Platform"));
    }

    @Test
    void shouldListProjects() throws Exception {
        when(projectService.getAllProjects())
                .thenReturn(List.of(sampleResponse()));

        mockMvc.perform(get("/api/projects"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].projectKey").value("NEXUS"));
    }

    @Test
    void shouldRejectLowercaseProjectKey() throws Exception {
        String json = """
                {
                  "projectKey": "nexus",
                  "name": "Nexus Platform",
                  "ownerId": 1
                }
                """;

        mockMvc.perform(
                        post("/api/projects")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json)
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.projectKey").exists());

        verifyNoInteractions(projectService);
    }

    @Test
    void shouldRejectMissingProjectName() throws Exception {
        String json = """
                {
                  "projectKey": "NEXUS",
                  "name": "",
                  "ownerId": 1
                }
                """;

        mockMvc.perform(
                        post("/api/projects")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json)
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.name").exists());

        verifyNoInteractions(projectService);
    }

    @Test
    void shouldRejectMissingOwnerId() throws Exception {
        String json = """
                {
                  "projectKey": "NEXUS",
                  "name": "Nexus Platform",
                  "ownerId": null
                }
                """;

        mockMvc.perform(
                        post("/api/projects")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json)
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.ownerId").exists());

        verifyNoInteractions(projectService);
    }


    @Test
    void shouldUpdateProjectAndReturn200() throws Exception {
        ProjectResponse updatedResponse = new ProjectResponse(
                5L,
                "NEXUS",
                "Nexus Enterprise Platform",
                "Updated engineering platform",
                1L,
                ProjectStatus.PLANNED,
                LocalDate.of(2026, 11, 1),
                LocalDate.of(2027, 6, 30)
        );

        when(projectService.updateProject(eq(5L), any()))
                .thenReturn(updatedResponse);

        String json = """
            {
              "name": "Nexus Enterprise Platform",
              "description": "Updated engineering platform",
              "ownerId": 1,
              "startDate": "2026-11-01",
              "endDate": "2027-06-30"
            }
            """;

        mockMvc.perform(
                        put("/api/projects/5")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.projectKey").value("NEXUS"))
                .andExpect(jsonPath("$.name").value("Nexus Enterprise Platform"))
                .andExpect(jsonPath("$.ownerId").value(1))
                .andExpect(jsonPath("$.status").value("PLANNED"))
                .andExpect(jsonPath("$.endDate").value("2027-06-30"));

        verify(projectService).updateProject(eq(5L), any());
    }

    @Test
    void shouldRejectUpdateWithBlankName() throws Exception {
        String json = """
            {
              "name": "",
              "description": "Updated description",
              "ownerId": 1
            }
            """;

        mockMvc.perform(
                        put("/api/projects/5")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json)
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.name").exists());

        verifyNoInteractions(projectService);
    }

    @Test
    void shouldRejectUpdateWithNullOwnerId() throws Exception {
        String json = """
            {
              "name": "Nexus Enterprise Platform",
              "ownerId": null
            }
            """;

        mockMvc.perform(
                        put("/api/projects/5")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json)
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.ownerId").exists());

        verifyNoInteractions(projectService);
    }


    @Test
    void shouldUpdateProjectStatusAndReturn200() throws Exception {
        ProjectResponse response = new ProjectResponse(
                5L,
                "NEXUS",
                "Nexus Platform",
                "Engineering platform",
                1L,
                ProjectStatus.ACTIVE,
                LocalDate.of(2026, 11, 1),
                LocalDate.of(2027, 3, 31)
        );

        when(projectService.updateProjectStatus(eq(5L), any()))
                .thenReturn(response);

        mockMvc.perform(
                        patch("/api/projects/5/status")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                            {"status":"ACTIVE"}
                            """)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projectKey").value("NEXUS"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        verify(projectService).updateProjectStatus(
                eq(5L),
                eq(new com.nexuslabs.employee_service.dto
                        .UpdateProjectStatusRequest(ProjectStatus.ACTIVE))
        );
    }

    @Test
    void shouldRejectMissingProjectStatus() throws Exception {
        mockMvc.perform(
                        patch("/api/projects/5/status")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}")
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").exists());

        verifyNoInteractions(projectService);
    }

    @Test
    void shouldRejectNullProjectStatus() throws Exception {
        mockMvc.perform(
                        patch("/api/projects/5/status")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                            {"status":null}
                            """)
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").exists());

        verifyNoInteractions(projectService);
    }

    @Test
    void shouldReturnConflictForInvalidStatusTransition() throws Exception {
        when(projectService.updateProjectStatus(eq(5L), any()))
                .thenThrow(
                        new com.nexuslabs.employee_service.exception
                                .InvalidProjectStatusTransitionException(
                                ProjectStatus.PLANNED,
                                ProjectStatus.COMPLETED
                        )
                );

        mockMvc.perform(
                        patch("/api/projects/5/status")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                            {"status":"COMPLETED"}
                            """)
                )
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    void shouldRejectUnsupportedProjectStatusWithoutStackTrace()
            throws Exception {

        mockMvc.perform(
                        patch("/api/projects/5/status")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                            {
                                "status": "ON_HOLD"
                            }
                            """)
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value(
                        "Invalid request body or unsupported field value"))
                .andExpect(jsonPath("$.trace").doesNotExist())
                .andExpect(jsonPath("$.exception").doesNotExist());

        verifyNoInteractions(projectService);
    }

    @Test
    void shouldRejectMalformedJsonWithoutStackTrace()
            throws Exception {

        mockMvc.perform(
                        patch("/api/projects/5/status")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                            {
                                "status": "ACTIVE"
                            """)
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value(
                        "Invalid request body or unsupported field value"))
                .andExpect(jsonPath("$.trace").doesNotExist())
                .andExpect(jsonPath("$.exception").doesNotExist());

        verifyNoInteractions(projectService);
    }

}
