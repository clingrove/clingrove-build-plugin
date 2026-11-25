package com.clingrove.build;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.gradle.api.Project;
import org.gradle.testfixtures.ProjectBuilder;
import org.junit.jupiter.api.Test;

class LibraryPluginTest {

    @Test
    void appliesPluginById() {
        Project project = ProjectBuilder.builder().build();

        project.getPluginManager().apply("com.clingrove.library");

        assertTrue(project.getPluginManager().hasPlugin("com.clingrove.library"));
        assertNotNull(project.getPlugins().findPlugin(LibraryPlugin.class));
    }
}
