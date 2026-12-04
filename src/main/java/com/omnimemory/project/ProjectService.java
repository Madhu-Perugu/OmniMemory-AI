package com.omnimemory.project;

import com.omnimemory.common.exception.BadRequestException;
import com.omnimemory.common.exception.ResourceNotFoundException;
import com.omnimemory.project.dto.CreateProjectRequest;
import com.omnimemory.project.dto.ProjectResponse;
import com.omnimemory.project.dto.UpdateProjectRequest;
import com.omnimemory.user.User;
import com.omnimemory.user.UserService;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manages user-owned projects and enforces tenant isolation.
 */
@Service
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final UserService userService;

    public ProjectService(ProjectRepository projectRepository, UserService userService) {
        this.projectRepository = projectRepository;
        this.userService = userService;
    }

    @Transactional
    public ProjectResponse create(String userId, CreateProjectRequest request) {
        User user = userService.findActiveUser(userId);
        Project project = new Project(user, request.name().trim(), trimToNull(request.description()));
        return ProjectResponse.from(projectRepository.save(project));
    }

    @Transactional(readOnly = true)
    public List<ProjectResponse> list(String userId, Boolean archived) {
        List<Project> projects = archived == null
                ? projectRepository.findAllByUserIdOrderByCreatedAtDesc(userId)
                : projectRepository.findAllByUserIdAndArchivedOrderByCreatedAtDesc(userId, archived);
        return projects.stream().map(ProjectResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public ProjectResponse get(String userId, String projectId) {
        return ProjectResponse.from(findOwnedProject(userId, projectId));
    }

    @Transactional
    public ProjectResponse update(String userId, String projectId, UpdateProjectRequest request) {
        Project project = findOwnedProject(userId, projectId);
        if (request.name() != null) {
            String trimmed = request.name().trim();
            if (trimmed.isEmpty()) {
                throw new BadRequestException("name must not be blank");
            }
            project.setName(trimmed);
        }
        if (request.description() != null) {
            project.setDescription(trimToNull(request.description()));
        }
        if (request.archived() != null) {
            project.setArchived(request.archived());
        }
        return ProjectResponse.from(projectRepository.save(project));
    }

    @Transactional(readOnly = true)
    public Project findOwnedProject(String userId, String projectId) {
        return projectRepository.findByIdAndUserId(projectId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
