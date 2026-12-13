package com.spylens.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * US31 — les secrets viennent d'un fichier .env (KEY=valeur) importé par
 * {@code spring.config.import=optional:file:.env[.properties]}, comme dans application.properties.
 */
class EnvFileImportTest {

    @Configuration
    static class Empty {}

    private ConfigurableApplicationContext start(String importValue) {
        return new SpringApplicationBuilder(Empty.class)
                .web(WebApplicationType.NONE)
                .logStartupInfo(false)
                .run("--spring.config.name=spylens-envtest", "--spring.config.import=" + importValue);
    }

    @Test
    void values_of_the_env_file_fill_the_placeholders(@TempDir Path dir) throws Exception {
        Path env = dir.resolve(".env");
        Files.writeString(env, "# commentaire\nMAIL_PASSWORD=mot-de-passe-test\nJWT_SECRET=secret-depuis-env\n");

        try (var ctx = start("optional:file:" + env.toAbsolutePath() + "[.properties]")) {
            assertThat(ctx.getEnvironment().getProperty("spring.mail.password")).isEqualTo("mot-de-passe-test");
            assertThat(ctx.getEnvironment().getProperty("jwt.secret")).isEqualTo("secret-depuis-env");
        }
    }

    @Test
    void missing_env_file_is_not_an_error(@TempDir Path dir) {
        try (var ctx = start("optional:file:" + dir.resolve("absent.env").toAbsolutePath() + "[.properties]")) {
            assertThat(ctx.getEnvironment().getProperty("spring.mail.password")).isEmpty();
            assertThat(ctx.getEnvironment().getProperty("jwt.secret")).isEqualTo("defaut");
        }
    }
}
