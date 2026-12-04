package com.omnimemory.conversation.dto;

import com.omnimemory.conversation.MessageRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Request payload to append a message to an existing conversation.
 */
public record AppendMessageRequest(
        @NotNull(message = "role is required")
        MessageRole role,
        @NotBlank(message = "content is required")
        String content) {
}
