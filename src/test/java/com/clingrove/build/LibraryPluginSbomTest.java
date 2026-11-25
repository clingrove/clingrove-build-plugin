package com.clingrove.build;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.cyclonedx.gradle.CyclonedxDirectTask;
import org.gradle.api.Project;
import org.gradle.api.Task;
import org.gradle.api.publish.PublishingExtension;
import org.gradle.api.publish.maven.MavenPublication;
import org.gradle.testfixtures.ProjectBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LibraryPluginSbomTest {

    private Project project;

    @BeforeEach
    void applyPlugin() {
        project = ProjectBuilder.builder().withName("demo-lib").build();
        project.getPluginManager().apply("com.clingrove.library");
        project.setVersion("0.0.1-SNAPSHOT");
    }

    private CyclonedxDirectTask sbomTask() {
        return project.getTasks().withType(CyclonedxDirectTask.class).getByName("cyclonedxDirectBom");
    }

    @Test
    void appliesCycloneDx() {
        assertTrue(project.getPluginManager().hasPlugin("org.cyclonedx.bom"));
    }

    @Test
    void sbomIsJsonOfRuntimeClasspathOnly() {
        CyclonedxDirectTask sbom = sbomTask();

        assertEquals(List.of("runtimeClasspath"), sbom.getIncludeConfigs().get());
        assertEquals("demo-lib-0.0.1-SNAPSHOT-cyclonedx.json",
                sbom.getJsonOutput().get().getAsFile().getName());
        assertFalse(sbom.getXmlOutput().isPresent());
    }

    @Test
    void buildDependsOnSbomTask() {
        Task build = project.getTasks().getByName("build");

        assertTrue(build.getTaskDependencies().getDependencies(build).contains(sbomTask()));
    }

    @Test
    void sbomIsAttachedToThePublication() {
        MavenPublication publication = (MavenPublication) project.getExtensions()
                .getByType(PublishingExtension.class).getPublications().getByName("mavenJava");

        assertTrue(publication.getArtifacts().stream().anyMatch(artifact ->
                "cyclonedx".equals(artifact.getClassifier()) && "json".equals(artifact.getExtension())));
    }
}
