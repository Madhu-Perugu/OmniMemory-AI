package com.omnimemory.project;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.omnimemory.common.exception.BadRequestException;
import com.omnimemory.common.exception.ResourceNotFoundException;
import com.omnimemory.project.dto.CreateProjectRequest;
import com.omnimemory.project.dto.ProjectResponse;
import com.omnimemory.project.dto.UpdateProjectRequest;
import com.omnimemory.user.User;
import com.omnimemory.user.UserService;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ProjectServiceTest {

    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private UserService userService;

    @InjectMocks
    private ProjectService projectService;

    @Test
    void createsProjectForActiveUser() {
        User alice = new User("alice", "alice@example.com", "hash");
        when(userService.findActiveUser("u-1")).thenReturn(alice);
        when(projectRepository.save(any(Project.class))).thenAnswer(inv -> inv.getArgument(0));

        ProjectResponse created = projectService.create(
                "u-1", new CreateProjectRequest(" OmniMemory ", " Core backend "));

        assertThat(created.name()).isEqualTo("OmniMemory");
        assertThat(created.description()).isEqualTo("Core backend");
        assertThat(created.archived()).isFalse();
    }

    @Test
    void throwsNotFoundWhenProjectNotOwnedByUser() {
        when(projectRepository.findByIdAndUserId("p-1", "u-2")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> projectService.get("u-2", "p-1"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void rejectsBlankNameOnUpdate() {
        User alice = new User("alice", "alice@example.com", "hash");
        Project project = new Project(alice, "OmniMemory", "desc");
        when(projectRepository.findByIdAndUserId("p-1", "u-1")).thenReturn(Optional.of(project));

        assertThatThrownBy(() -> projectService.update("u-1", "p-1", new UpdateProjectRequest("  ", null, null)))
                .isInstanceOf(BadRequestException.class);
    }
}
