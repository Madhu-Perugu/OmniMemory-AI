package com.omnimemory.project;

import com.omnimemory.auth.CurrentUser;
import com.omnimemory.auth.UserPrincipal;
import com.omnimemory.project.dto.CreateProjectRequest;
import com.omnimemory.project.dto.ProjectResponse;
import com.omnimemory.project.dto.UpdateProjectRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for managing user projects.
 */
@RestController
@RequestMapping("/api/v1/projects")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectResponse create(
            @CurrentUser UserPrincipal principal,
            @Valid @RequestBody CreateProjectRequest request) {
        return projectService.create(principal.userId(), request);
    }

    @GetMapping
    public List<ProjectResponse> list(
            @CurrentUser UserPrincipal principal,
            @RequestParam(required = false) Boolean archived) {
        return projectService.list(principal.userId(), archived);
    }

    @GetMapping("/{projectId}")
    public ProjectResponse get(
            @CurrentUser UserPrincipal principal,
            @PathVariable String projectId) {
        return projectService.get(principal.userId(), projectId);
    }

    @PatchMapping("/{projectId}")
    public ProjectResponse update(
            @CurrentUser UserPrincipal principal,
            @PathVariable String projectId,
            @Valid @RequestBody UpdateProjectRequest request) {
        return projectService.update(principal.userId(), projectId, request);
    }
}
