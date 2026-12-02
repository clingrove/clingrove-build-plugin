package com.clingrove.build;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.GradleRunner;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Drives real Gradle builds of a sample service that applies {@code com.clingrove.service}.
 *
 * <p>The clingrove version set and platform-core are stubs in a local Maven repo, because CI of this
 * repo has no token to read other repos' GitHub Packages. Spring Boot comes from Maven Central.
 */
class ServicePluginFunctionalTest {

    private static final String TRAIN = "2026.1.3";

    @TempDir
    Path projectDir;

    @Test
    void bootJarBuildsAppJarWithLibVersionFromTrain() throws IOException {
        writeService("clingrove { train = '" + TRAIN + "' }");

        BuildResult result = runner("bootJar").build();

        assertEquals(TaskOutcome.SUCCESS, result.task(":bootJar").getOutcome());
        Path appJar = projectDir.resolve("build/libs/app.jar");
        assertTrue(Files.isRegularFile(appJar), "missing build/libs/app.jar");
        try (JarFile jar = new JarFile(appJar.toFile())) {
            assertNotNull(jar.getEntry("BOOT-INF/lib/clingrove-platform-core-1.0.0.jar"), "platform-core from the train");
            assertNotNull(jar.getEntry("BOOT-INF/layers.idx"), "layered jar");
            assertNotNull(jar.getEntry("META-INF/build-info.properties"), "build info");
        }
    }

    @Test
    void buildRunsJUnitTestWritesCoverageAndNoPlainJar() throws IOException {
        writeService("clingrove { train = '" + TRAIN + "' }");
        write("src/test/java/demo/DemoTest.java", """
                package demo;

                import org.junit.jupiter.api.Test;

                class DemoTest {
                    @Test
                    void runs() {
                    }
                }
                """);

        BuildResult result = runner("build").build();

        assertEquals(TaskOutcome.SUCCESS, result.task(":test").getOutcome());
        assertEquals(TaskOutcome.SUCCESS, result.task(":jacocoTestReport").getOutcome());
        assertEquals(TaskOutcome.SKIPPED, result.task(":jar").getOutcome());
        assertFalse(Files.exists(projectDir.resolve("build/libs/demo-service-plain.jar")), "plain jar");
    }

    @Test
    void missingTrainFailsWithClearMessage() throws IOException {
        writeService("");

        BuildResult result = runner("bootJar").buildAndFail();

        assertTrue(result.getOutput().contains("clingrove.train is required"), result.getOutput());
    }

    private void writeService(String clingroveBlock) throws IOException {
        write("settings.gradle", "rootProject.name = 'demo-service'\n");
        write("build.gradle", """
                plugins {
                    id 'com.clingrove.service'
                }

                %s

                // Stubs instead of GitHub Packages: com.clingrove comes only from this repo.
                repositories {
                    exclusiveContent {
                        forRepository { maven { url = uri('stub-repo') } }
                        filter { includeGroup 'com.clingrove' }
                    }
                }

                dependencies {
                    implementation 'org.springframework.boot:spring-boot-starter'
                    implementation 'com.clingrove:clingrove-platform-core'
                    testImplementation 'org.springframework.boot:spring-boot-starter-test'
                }
                """.formatted(clingroveBlock));
        write("src/main/java/demo/DemoApplication.java", """
                package demo;

                import org.springframework.boot.SpringApplication;
                import org.springframework.boot.autoconfigure.SpringBootApplication;

                @SpringBootApplication
                public class DemoApplication {
                    public static void main(String[] args) {
                        SpringApplication.run(DemoApplication.class, args);
                    }
                }
                """);
        writeStub("clingrove-platform-dependencies", TRAIN, """
                <packaging>pom</packaging>
                <dependencyManagement><dependencies><dependency>
                  <groupId>com.clingrove</groupId>
                  <artifactId>clingrove-platform-core</artifactId>
                  <version>1.0.0</version>
                </dependency></dependencies></dependencyManagement>
                """);
        writeStub("clingrove-platform-core", "1.0.0", "");
        Path coreJar = projectDir.resolve(
                "stub-repo/com/clingrove/clingrove-platform-core/1.0.0/clingrove-platform-core-1.0.0.jar");
        // With a manifest: bootJar leaves out a jar without any entry.
        Manifest manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        new JarOutputStream(Files.newOutputStream(coreJar), manifest).close();
    }

    private void writeStub(String artifact, String version, String pomBody) throws IOException {
        write("stub-repo/com/clingrove/" + artifact + "/" + version + "/" + artifact + "-" + version + ".pom", """
                <project xmlns="http://maven.apache.org/POM/4.0.0">
                <modelVersion>4.0.0</modelVersion>
                <groupId>com.clingrove</groupId>
                <artifactId>%s</artifactId>
                <version>%s</version>
                %s</project>
                """.formatted(artifact, version, pomBody));
    }

    private void write(String relativePath, String content) throws IOException {
        Path file = projectDir.resolve(relativePath);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    private GradleRunner runner(String... arguments) {
        GradleRunner runner = GradleRunner.create()
                .withProjectDir(projectDir.toFile())
                .withPluginClasspath()
                .withArguments(arguments);
        String testKitDir = System.getProperty("clingrove.testkit.dir");
        if (testKitDir != null) {
            runner.withTestKitDir(new File(testKitDir));
        }
        return runner;
    }
}
