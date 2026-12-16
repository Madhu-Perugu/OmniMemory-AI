package com.omnimemory.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.omnimemory.auth.UserPrincipal;
import com.omnimemory.common.exception.BadRequestException;
import com.omnimemory.common.exception.UnauthorizedException;
import com.omnimemory.mcp.OmniMemoryMcpTools.DeleteMemoryResult;
import com.omnimemory.mcp.OmniMemoryMcpTools.ListMemoriesResult;
import com.omnimemory.mcp.OmniMemoryMcpTools.SearchMemoriesResult;
import com.omnimemory.memory.ContextService;
import com.omnimemory.memory.MemoryCategory;
import com.omnimemory.memory.MemoryScope;
import com.omnimemory.memory.MemoryService;
import com.omnimemory.memory.dto.CreateMemoryRequest;
import com.omnimemory.memory.dto.MemoryResponse;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.server.McpSyncServerExchange;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.mcp.McpToolUtils;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

@ExtendWith(MockitoExtension.class)
class OmniMemoryMcpToolsTest {

    @Mock
    private MemoryService memoryService;

    @Mock
    private ContextService contextService;

    @Mock
    private com.omnimemory.project.ProjectService projectService;

    @Mock
    private com.omnimemory.session.SessionService sessionService;

    private OmniMemoryMcpTools tools;

    @BeforeEach
    void setUp() {
        tools = new OmniMemoryMcpTools(memoryService, contextService, projectService, sessionService);
    }

    @Test
    void rejectsUnauthenticatedToolCall() {
        ToolContext emptyContext = new ToolContext(Map.of());
        assertThatThrownBy(() -> tools.searchMemories("java", null, null, null, null, 10, emptyContext))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void saveMemoryDerivesTitleAndDefaultsCategoryToFact() {
        ToolContext ctx = authToolContext("u-1", "alice");
        when(memoryService.create(eq("u-1"), any())).thenReturn(sampleMemory("m-1", "Use Java 25"));

        tools.saveMemory("Use Java 25 across all modules", MemoryScope.GLOBAL,
                null, null, null, null, 4, 0.9, "java", null, null, null, ctx);

        ArgumentCaptor<CreateMemoryRequest> captor = ArgumentCaptor.forClass(CreateMemoryRequest.class);
        verify(memoryService).create(eq("u-1"), captor.capture());
        assertThat(captor.getValue().title()).isEqualTo("Use Java 25 across all modules");
        assertThat(captor.getValue().category()).isEqualTo(MemoryCategory.FACT);
        assertThat(captor.getValue().importance()).isEqualTo(4);
    }

    @Test
    void saveMemoryRejectsInvalidExpiresAtFormat() {
        ToolContext ctx = authToolContext("u-1", "alice");
        assertThatThrownBy(() -> tools.saveMemory(
                "Some content", MemoryScope.GLOBAL, "Title", MemoryCategory.FACT,
                null, null, 3, 1.0, null, "not-a-timestamp", null, null, ctx))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void searchMemoriesAppliesLimit() {
        ToolContext ctx = authToolContext("u-1", "alice");
        when(memoryService.search("u-1", null, null, null, null, "java", true))
                .thenReturn(List.of(sampleMemory("m-1", "A"), sampleMemory("m-2", "B"), sampleMemory("m-3", "C")));

        SearchMemoriesResult result = tools.searchMemories("java", null, null, null, null, 2, ctx);
        assertThat(result.totalReturned()).isEqualTo(2);
        assertThat(result.memories()).extracting(MemoryResponse::id).containsExactly("m-1", "m-2");
    }

    @Test
    void listMemoriesPaginatesResults() {
        ToolContext ctx = authToolContext("u-1", "alice");
        when(memoryService.listPaged("u-1", MemoryScope.GLOBAL, null, null, true, 1, 2))
                .thenReturn(new PageImpl<>(List.of(sampleMemory("m-3", "C")), PageRequest.of(1, 2), 3));

        ListMemoriesResult result = tools.listMemories(MemoryScope.GLOBAL, null, null, true, 1, 2, ctx);
        assertThat(result.total()).isEqualTo(3);
        assertThat(result.memories()).extracting(MemoryResponse::id).containsExactly("m-3");
    }

    @Test
    void listMemoriesHandlesEmptyResultsAndPageBeyondEnd() {
        ToolContext ctx = authToolContext("u-1", "alice");
        when(memoryService.listPaged("u-1", null, null, null, true, 0, 20))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        ListMemoriesResult empty = tools.listMemories(null, null, null, true, 0, 20, ctx);
        assertThat(empty.memories()).isEmpty();
        assertThat(empty.total()).isZero();

        when(memoryService.listPaged("u-1", null, null, null, true, 5, 10))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(5, 10), 2));

        ListMemoriesResult beyond = tools.listMemories(null, null, null, true, 5, 10, ctx);
        assertThat(beyond.memories()).isEmpty();
        assertThat(beyond.total()).isEqualTo(2);
    }

    @Test
    void listMemoriesHandlesIntegerMaxPageWithoutOverflow() {
        ToolContext ctx = authToolContext("u-1", "alice");
        when(memoryService.listPaged("u-1", null, null, null, true, Integer.MAX_VALUE, 100))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(Integer.MAX_VALUE, 100), 2));

        ListMemoriesResult result = tools.listMemories(null, null, null, true, Integer.MAX_VALUE, 100, ctx);
        assertThat(result.memories()).isEmpty();
        assertThat(result.page()).isEqualTo(Integer.MAX_VALUE);
        assertThat(result.size()).isEqualTo(100);
        assertThat(result.total()).isEqualTo(2);
    }

    @Test
    void listMemoriesClampsMinAndMaxPageSize() {
        ToolContext ctx = authToolContext("u-1", "alice");
        when(memoryService.listPaged("u-1", null, null, null, true, 0, 1))
                .thenReturn(new PageImpl<>(List.of(sampleMemory("m-1", "A")), PageRequest.of(0, 1), 2));

        ListMemoriesResult minSize = tools.listMemories(null, null, null, true, -3, 0, ctx);
        assertThat(minSize.page()).isZero();
        assertThat(minSize.size()).isEqualTo(1);
        assertThat(minSize.memories()).extracting(MemoryResponse::id).containsExactly("m-1");

        when(memoryService.listPaged("u-1", null, null, null, true, 0, 100))
                .thenReturn(new PageImpl<>(List.of(sampleMemory("m-1", "A"), sampleMemory("m-2", "B")),
                        PageRequest.of(0, 100), 2));

        ListMemoriesResult maxSize = tools.listMemories(null, null, null, true, 0, 500, ctx);
        assertThat(maxSize.size()).isEqualTo(100);
        assertThat(maxSize.memories()).hasSize(2);
    }

    @Test
    void searchMemoriesClampsMinAndMaxLimits() {
        ToolContext ctx = authToolContext("u-1", "alice");
        when(memoryService.search("u-1", null, null, null, null, "java", true))
                .thenReturn(List.of(sampleMemory("m-1", "A"), sampleMemory("m-2", "B")));

        SearchMemoriesResult minLimit = tools.searchMemories("java", null, null, null, null, 0, ctx);
        assertThat(minLimit.totalReturned()).isEqualTo(1);

        SearchMemoriesResult maxLimit = tools.searchMemories("java", null, null, null, null, 500, ctx);
        assertThat(maxLimit.totalReturned()).isEqualTo(2);
    }

    @Test
    void deleteMemoryCallsDeactivate() {
        ToolContext ctx = authToolContext("u-1", "alice");
        DeleteMemoryResult result = tools.deleteMemory("m-1", ctx);
        verify(memoryService).deactivate("u-1", "m-1");
        assertThat(result.deactivated()).isTrue();
    }

    @Test
    void listsAndCreatesProjectsAndSessionsAndGetsHistory() {
        ToolContext ctx = authToolContext("u-1", "alice");
        Instant now = Instant.now();
        com.omnimemory.project.dto.ProjectResponse proj =
                new com.omnimemory.project.dto.ProjectResponse("p-1", "Omni", "desc", false, now, now);
        when(projectService.list("u-1", false)).thenReturn(List.of(proj));
        when(projectService.create(eq("u-1"), any())).thenReturn(proj);

        assertThat(tools.listProjects(false, ctx).totalReturned()).isEqualTo(1);
        assertThat(tools.createProject("Omni", "desc", ctx).id()).isEqualTo("p-1");

        com.omnimemory.session.dto.SessionResponse sess =
                new com.omnimemory.session.dto.SessionResponse(
                        "s-1", "p-1", "cursor", com.omnimemory.session.SessionStatus.ACTIVE, now, null);
        when(sessionService.list("u-1", "p-1", com.omnimemory.session.SessionStatus.ACTIVE))
                .thenReturn(List.of(sess));
        assertThat(tools.listSessions("p-1", com.omnimemory.session.SessionStatus.ACTIVE, ctx).totalReturned())
                .isEqualTo(1);

        com.omnimemory.session.dto.SessionResponse closedSess =
                new com.omnimemory.session.dto.SessionResponse(
                        "s-1", "p-1", "cursor", com.omnimemory.session.SessionStatus.CLOSED, now, now);
        when(sessionService.create(eq("u-1"), any())).thenReturn(sess);
        when(sessionService.close("u-1", "s-1")).thenReturn(closedSess);
        assertThat(tools.createSession("p-1", "cursor", ctx).id()).isEqualTo("s-1");
        assertThat(tools.closeSession("s-1", ctx).status())
                .isEqualTo(com.omnimemory.session.SessionStatus.CLOSED);

        when(memoryService.getHistory("u-1", "m-2"))
                .thenReturn(List.of(sampleMemory("m-1", "V1"), sampleMemory("m-2", "V2")));
        var history = tools.getMemoryHistory("m-2", ctx);
        assertThat(history.totalVersions()).isEqualTo(2);
        assertThat(history.versions()).extracting(MemoryResponse::id).containsExactly("m-1", "m-2");
    }

    private ToolContext authToolContext(String userId, String username) {
        McpSyncServerExchange exchange = mock(McpSyncServerExchange.class);
        when(exchange.transportContext()).thenReturn(
                McpTransportContext.create(Map.of(
                        McpServerConfig.USER_PRINCIPAL_KEY, new UserPrincipal(userId, username))));
        return new ToolContext(Map.of(McpToolUtils.TOOL_CONTEXT_MCP_EXCHANGE_KEY, exchange));
    }

    private MemoryResponse sampleMemory(String id, String title) {
        Instant now = Instant.now();
        return new MemoryResponse(
                id, MemoryScope.GLOBAL, null, null, null, null, null, null,
                MemoryCategory.FACT, title, "Content", null, 3, 1.0, null,
                true, false, false, now, now);
    }
}
