package com.omnimemory.memory;

import com.omnimemory.auth.CurrentUser;
import com.omnimemory.auth.UserPrincipal;
import com.omnimemory.memory.dto.CreateMemoryRequest;
import com.omnimemory.memory.dto.ExpiredCleanupResponse;
import com.omnimemory.memory.dto.MemoryExportResponse;
import com.omnimemory.memory.dto.MemoryImportRequest;
import com.omnimemory.memory.dto.MemoryImportResponse;
import com.omnimemory.memory.dto.MemoryResponse;
import com.omnimemory.memory.dto.UpdateMemoryRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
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
 * REST endpoints for storing, searching, updating, and deactivating memories.
 */
@RestController
@RequestMapping("/api/v1/memories")
public class MemoryController {

    private final MemoryService memoryService;

    public MemoryController(MemoryService memoryService) {
        this.memoryService = memoryService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MemoryResponse create(
            @CurrentUser UserPrincipal principal,
            @Valid @RequestBody CreateMemoryRequest request) {
        return memoryService.create(principal.userId(), request);
    }

    @GetMapping
    public List<MemoryResponse> search(
            @CurrentUser UserPrincipal principal,
            @RequestParam(required = false) MemoryScope scope,
            @RequestParam(required = false) String projectId,
            @RequestParam(required = false) String sessionId,
            @RequestParam(required = false) MemoryCategory category,
            @RequestParam(required = false) String query,
            @RequestParam(required = false) Boolean active) {
        return memoryService.search(principal.userId(), scope, projectId, sessionId, category, query, active);
    }

    @GetMapping("/export")
    public MemoryExportResponse exportMemories(
            @CurrentUser UserPrincipal principal,
            @RequestParam(defaultValue = "false") boolean includeInactive) {
        return memoryService.exportMemories(principal.userId(), includeInactive);
    }

    @GetMapping("/page")
    public org.springframework.data.domain.Page<MemoryResponse> listPaged(
            @CurrentUser UserPrincipal principal,
            @RequestParam(required = false) MemoryScope scope,
            @RequestParam(required = false) String projectId,
            @RequestParam(required = false) String sessionId,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return memoryService.listPaged(principal.userId(), scope, projectId, sessionId, active, page, size);
    }

    @PostMapping("/import")
    @ResponseStatus(HttpStatus.CREATED)
    public MemoryImportResponse importMemories(
            @CurrentUser UserPrincipal principal,
            @Valid @RequestBody MemoryImportRequest request) {
        return memoryService.importMemories(principal.userId(), request);
    }

    @GetMapping("/{memoryId}")
    public MemoryResponse get(
            @CurrentUser UserPrincipal principal,
            @PathVariable String memoryId) {
        return memoryService.get(principal.userId(), memoryId);
    }

    @GetMapping("/{memoryId}/history")
    public List<MemoryResponse> getHistory(
            @CurrentUser UserPrincipal principal,
            @PathVariable String memoryId) {
        return memoryService.getHistory(principal.userId(), memoryId);
    }

    @PatchMapping("/{memoryId}")
    public MemoryResponse update(
            @CurrentUser UserPrincipal principal,
            @PathVariable String memoryId,
            @Valid @RequestBody UpdateMemoryRequest request) {
        return memoryService.update(principal.userId(), memoryId, request);
    }

    @DeleteMapping("/expired")
    public ExpiredCleanupResponse deactivateExpired(@CurrentUser UserPrincipal principal) {
        return memoryService.deactivateExpired(principal.userId());
    }

    @DeleteMapping("/{memoryId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivate(
            @CurrentUser UserPrincipal principal,
            @PathVariable String memoryId) {
        memoryService.deactivate(principal.userId(), memoryId);
    }
}
