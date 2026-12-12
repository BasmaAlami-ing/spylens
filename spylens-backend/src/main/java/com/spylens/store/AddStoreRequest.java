package com.spylens.store;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

public record AddStoreRequest(
        @NotBlank
        @Schema(description = "URL ou domaine de la boutique concurrente", example = "https://www.allbirds.com")
        String url
) {}
