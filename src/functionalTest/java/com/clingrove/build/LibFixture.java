package com.clingrove.build;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.gradle.testkit.runner.GradleRunner;

/**
 * A minimal lib project in a temp folder that applies {@code com.clingrove.library}:
 * settings.gradle, build.gradle, one main class and one passing JUnit 5 test.
 */
final class LibFixture {

    static final String NAME = "demo-lib";
    static final String VERSION = "0.0.1-SNAPSHOT";

    private final Path dir;
    private final List<String> dependencies = new ArrayList<>();
    private String description = "Functional test fixture";

    LibFixture(Path dir) {
        this.dir = dir;
        write("settings.gradle", "rootProject.name = '" + NAME + "'\n");
        write("src/main/java/demo/Greeter.java", """
                package demo;

                /** Says hello. */
                public class Greeter {
                    /**
                     * Builds a greeting.
                     * @param name who to greet
                     * @return the greeting
                     */
                    public String greet(String name) {
                        return "Hello, " + name;
                    }
                }
                """);
        write("src/test/java/demo/GreeterTest.java", """
                package demo;

                import static org.junit.jupiter.api.Assertions.assertEquals;

                import org.junit.jupiter.api.Test;

                class GreeterTest {
                    @Test
                    void greets() {
                        assertEquals("Hello, Ada", new Greeter().greet("Ada"));
                    }
                }
                """);
    }

    LibFixture withoutDescription() {
        description = null;
        return this;
    }

    LibFixture withImplementation(String notation) {
        dependencies.add("implementation '" + notation + "'");
        return this;
    }

    LibFixture write(String relativePath, String content) {
        Path file = dir.resolve(relativePath);
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return this;
    }

    Path file(String relativePath) {
        return dir.resolve(relativePath);
    }

    String read(String relativePath) {
        try {
            return Files.readString(file(relativePath), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Writes build.gradle and returns a runner for the given arguments. */
    GradleRunner runner(String... arguments) {
        write("build.gradle", buildGradle());
        GradleRunner runner = GradleRunner.create()
                .withProjectDir(dir.toFile())
                .withPluginClasspath()
                .withArguments(arguments);
        String testKitDir = System.getProperty("clingrove.testkit.dir");
        if (testKitDir != null) {
            runner.withTestKitDir(new File(testKitDir));
        }
        return runner;
    }

    private String buildGradle() {
        StringBuilder build = new StringBuilder("""
                plugins {
                    id 'com.clingrove.library'
                }

                group = 'com.clingrove'
                version = '%s'
                """.formatted(VERSION));
        if (description != null) {
            build.append("description = '").append(description).append("'\n");
        }
        build.append("""

                repositories {
                    mavenCentral()
                }

                dependencies {
                """);
        dependencies.forEach(dependency -> build.append("    ").append(dependency).append('\n'));
        build.append("}\n");
        return build.toString();
    }
}
