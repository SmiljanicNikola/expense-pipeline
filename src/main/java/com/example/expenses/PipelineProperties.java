package com.example.expenses;

import jakarta.validation.constraints.NotNull;
import java.nio.file.Path;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("pipeline")
public record PipelineProperties(
        @NotNull Path claimsFile,
        @NotNull Path documentsDir,
        @NotNull Path resultsFile,
        @NotNull Path reportFile,
        @NotNull Path cacheDir) {
}
