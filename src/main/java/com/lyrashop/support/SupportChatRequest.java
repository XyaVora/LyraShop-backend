package com.lyrashop.support;

import java.util.List;
import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SupportChatRequest(
        @NotBlank @Size(max = 500) String message,
        @Size(max = 8) List<@NotNull @Valid Message> history,
        UUID productId,
        @Size(max = 200) @Pattern(regexp = "[a-z0-9]+(?:-[a-z0-9]+)*") String productSlug
) {
    public record Message(
            @NotNull @Pattern(regexp = "user|assistant") String role,
            @NotBlank @Size(max = 800) String text
    ) {}
}
