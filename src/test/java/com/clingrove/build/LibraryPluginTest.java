package com.clingrove.build;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.gradle.api.Project;
import org.gradle.api.plugins.JavaPluginExtension;
import org.gradle.api.tasks.compile.JavaCompile;
import org.gradle.api.tasks.testing.junitplatform.JUnitPlatformOptions;
import org.gradle.testfixtures.ProjectBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LibraryPluginTest {

    private Project project;

    @BeforeEach
    void applyPlugin() {
        project = ProjectBuilder.builder().build();
        project.getPluginManager().apply("com.clingrove.library");
    }

    @Test
    void registersPluginById() {
        assertTrue(project.getPluginManager().hasPlugin("com.clingrove.library"));
        assertNotNull(project.getPlugins().findPlugin(LibraryPlugin.class));
    }

    @Test
    void appliesJavaLibraryAndJacoco() {
        assertTrue(project.getPluginManager().hasPlugin("java-library"));
        assertTrue(project.getPluginManager().hasPlugin("jacoco"));
    }

    @Test
    void usesJava21Toolchain() {
        JavaPluginExtension java = project.getExtensions().getByType(JavaPluginExtension.class);
        assertEquals(21, java.getToolchain().getLanguageVersion().get().asInt());
    }

    @Test
    void compileArgsContainParametersAndWerror() {
        JavaCompile compile = (JavaCompile) project.getTasks().getByName("compileJava");
        List<String> args = compile.getOptions().getCompilerArgs();
        assertTrue(args.contains("-parameters"), args::toString);
        assertTrue(args.contains("-Werror"), args::toString);
        assertTrue(args.contains("-Xlint:all"), args::toString);
        assertEquals("UTF-8", compile.getOptions().getEncoding());
    }

    @Test
    void registersSourcesAndJavadocJars() {
        assertNotNull(project.getTasks().findByName("sourcesJar"));
        assertNotNull(project.getTasks().findByName("javadocJar"));
    }

    @Test
    void testTaskUsesJUnitPlatform() {
        var test = project.getTasks().withType(org.gradle.api.tasks.testing.Test.class).getByName("test");
        assertInstanceOf(JUnitPlatformOptions.class, test.getOptions());
    }

    @Test
    void checkDependsOnJacocoReport() {
        var check = project.getTasks().getByName("check");
        var report = project.getTasks().getByName("jacocoTestReport");
        assertTrue(check.getTaskDependencies().getDependencies(check).contains(report));
    }
}
