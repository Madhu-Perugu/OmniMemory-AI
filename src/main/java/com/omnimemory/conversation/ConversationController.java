package com.omnimemory.conversation;

import com.omnimemory.auth.CurrentUser;
import com.omnimemory.auth.UserPrincipal;
import com.omnimemory.conversation.dto.AppendMessageRequest;
import com.omnimemory.conversation.dto.ConversationResponse;
import com.omnimemory.conversation.dto.CreateConversationRequest;
import com.omnimemory.conversation.dto.MessageResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for conversations and ordered messages.
 */
@RestController
@RequestMapping("/api/v1/conversations")
public class ConversationController {

    private final ConversationService conversationService;

    public ConversationController(ConversationService conversationService) {
        this.conversationService = conversationService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ConversationResponse create(
            @CurrentUser UserPrincipal principal,
            @Valid @RequestBody CreateConversationRequest request) {
        return conversationService.create(principal.userId(), request);
    }

    @GetMapping
    public List<ConversationResponse> list(
            @CurrentUser UserPrincipal principal,
            @RequestParam(required = false) String projectId,
            @RequestParam(required = false) String sessionId) {
        return conversationService.list(principal.userId(), projectId, sessionId);
    }

    @GetMapping("/{conversationId}")
    public ConversationResponse get(
            @CurrentUser UserPrincipal principal,
            @PathVariable String conversationId) {
        return conversationService.get(principal.userId(), conversationId);
    }

    @PostMapping("/{conversationId}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageResponse appendMessage(
            @CurrentUser UserPrincipal principal,
            @PathVariable String conversationId,
            @Valid @RequestBody AppendMessageRequest request) {
        return conversationService.appendMessage(principal.userId(), conversationId, request);
    }

    @GetMapping("/{conversationId}/messages")
    public List<MessageResponse> listMessages(
            @CurrentUser UserPrincipal principal,
            @PathVariable String conversationId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return conversationService.listMessages(principal.userId(), conversationId, page, size);
    }
}
