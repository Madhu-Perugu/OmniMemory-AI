package com.omnimemory.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OmniMemoryMcpToolsTest {

    @Mock
    private MemoryService memoryService;

    @Mock
    private ContextService contextService;

    @InjectMocks
    private OmniMemoryMcpTools tools;

    @AfterEach
    void tearDown() {
        McpAuthContext.clear();
    }

    @Test
    void rejectsUnauthenticatedToolCall() {
        assertThatThrownBy(() -> tools.searchMemories("java", null, null, null, null, 10))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void saveMemoryDerivesTitleAndDefaultsCategoryToFact() {
        McpAuthContext.set(new UserPrincipal("u-1", "alice"));
        when(memoryService.create(eq("u-1"), any())).thenReturn(sampleMemory("m-1", "Use Java 25"));

        tools.saveMemory("Use Java 25 across all modules", MemoryScope.GLOBAL,
                null, null, null, null, 4, 0.9, "java", null, null, null);

        ArgumentCaptor<CreateMemoryRequest> captor = ArgumentCaptor.forClass(CreateMemoryRequest.class);
        verify(memoryService).create(eq("u-1"), captor.capture());
        assertThat(captor.getValue().title()).isEqualTo("Use Java 25 across all modules");
        assertThat(captor.getValue().category()).isEqualTo(MemoryCategory.FACT);
        assertThat(captor.getValue().importance()).isEqualTo(4);
    }

    @Test
    void saveMemoryRejectsInvalidExpiresAtFormat() {
        McpAuthContext.set(new UserPrincipal("u-1", "alice"));
        assertThatThrownBy(() -> tools.saveMemory(
                "Some content", MemoryScope.GLOBAL, "Title", MemoryCategory.FACT,
                null, null, 3, 1.0, null, "not-a-timestamp", null, null))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void searchMemoriesAppliesLimit() {
        McpAuthContext.set(new UserPrincipal("u-1", "alice"));
        when(memoryService.search("u-1", null, null, null, null, "java", true))
                .thenReturn(List.of(sampleMemory("m-1", "A"), sampleMemory("m-2", "B"), sampleMemory("m-3", "C")));

        SearchMemoriesResult result = tools.searchMemories("java", null, null, null, null, 2);
        assertThat(result.totalReturned()).isEqualTo(2);
        assertThat(result.memories()).extracting(MemoryResponse::id).containsExactly("m-1", "m-2");
    }

    @Test
    void listMemoriesPaginatesResults() {
        McpAuthContext.set(new UserPrincipal("u-1", "alice"));
        when(memoryService.search("u-1", MemoryScope.GLOBAL, null, null, null, null, true))
                .thenReturn(List.of(sampleMemory("m-1", "A"), sampleMemory("m-2", "B"), sampleMemory("m-3", "C")));

        ListMemoriesResult result = tools.listMemories(MemoryScope.GLOBAL, null, null, true, 1, 2);
        assertThat(result.total()).isEqualTo(3);
        assertThat(result.memories()).extracting(MemoryResponse::id).containsExactly("m-3");
    }

    @Test
    void deleteMemoryCallsDeactivate() {
        McpAuthContext.set(new UserPrincipal("u-1", "alice"));
        DeleteMemoryResult result = tools.deleteMemory("m-1");
        verify(memoryService).deactivate("u-1", "m-1");
        assertThat(result.deactivated()).isTrue();
    }

    private MemoryResponse sampleMemory(String id, String title) {
        Instant now = Instant.now();
        return new MemoryResponse(
                id, MemoryScope.GLOBAL, null, null, null, null, null, null,
                MemoryCategory.FACT, title, "Content", null, 3, 1.0, null,
                true, false, false, now, now);
    }
}
