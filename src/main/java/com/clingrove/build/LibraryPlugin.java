package com.clingrove.build;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.artifacts.dsl.DependencyHandler;
import org.gradle.api.plugins.JavaLibraryPlugin;
import org.gradle.api.plugins.JavaPluginExtension;
import org.gradle.api.tasks.compile.JavaCompile;
import org.gradle.api.tasks.javadoc.Javadoc;
import org.gradle.api.tasks.testing.Test;
import org.gradle.api.tasks.testing.logging.TestExceptionFormat;
import org.gradle.api.tasks.testing.logging.TestLogEvent;
import org.gradle.external.javadoc.StandardJavadocDocletOptions;
import org.gradle.jvm.toolchain.JavaLanguageVersion;
import org.gradle.testing.jacoco.plugins.JacocoPlugin;
import org.gradle.testing.jacoco.tasks.JacocoReport;

/**
 * Build conventions for every Clingrove platform lib.
 *
 * <p>Applied with {@code plugins { id 'com.clingrove.library' version '1.0.0-SNAPSHOT' }}.
 * Each concern lives in its own method so later tasks (publishing, SBOM) can add theirs.
 */
public class LibraryPlugin implements Plugin<Project> {

    /** Java language version every lib compiles and tests with. */
    static final int JAVA_VERSION = 21;

    /** JUnit 5 BOM version added to every lib's test classpath. Change it here only. */
    static final String JUNIT_VERSION = "5.14.4";

    static final List<String> COMPILER_ARGS = List.of("-parameters", "-Xlint:all", "-Werror");

    private static final String ENCODING = StandardCharsets.UTF_8.name();

    @Override
    public void apply(Project project) {
        project.getPluginManager().apply(JavaLibraryPlugin.class);

        configureJava(project);
        configureCompile(project);
        configureJavadoc(project);
        configureTests(project);
        configureCoverage(project);
        // CLG-4: publishing (maven-publish to Maven Local)
        // CLG-5: SBOM generation
    }

    private void configureJava(Project project) {
        JavaPluginExtension java = project.getExtensions().getByType(JavaPluginExtension.class);
        java.getToolchain().getLanguageVersion().set(JavaLanguageVersion.of(JAVA_VERSION));
        java.withSourcesJar();
        java.withJavadocJar();
    }

    private void configureCompile(Project project) {
        project.getTasks().withType(JavaCompile.class).configureEach(compile -> {
            compile.getOptions().setEncoding(ENCODING);
            compile.getOptions().getCompilerArgs().addAll(COMPILER_ARGS);
        });
    }

    private void configureJavadoc(Project project) {
        project.getTasks().withType(Javadoc.class).configureEach(javadoc -> {
            javadoc.setFailOnError(true);
            StandardJavadocDocletOptions options = (StandardJavadocDocletOptions) javadoc.getOptions();
            options.setEncoding(ENCODING);
            // Broken Javadoc fails the build; missing comments only warn.
            options.addBooleanOption("Xdoclint:all,-missing", true);
        });
    }

    private void configureTests(Project project) {
        project.getTasks().withType(Test.class).configureEach(test -> {
            test.useJUnitPlatform();
            test.testLogging(logging -> {
                logging.events(TestLogEvent.FAILED);
                logging.setExceptionFormat(TestExceptionFormat.FULL);
            });
        });

        DependencyHandler dependencies = project.getDependencies();
        dependencies.add("testImplementation",
                dependencies.platform("org.junit:junit-bom:" + JUNIT_VERSION));
        dependencies.add("testImplementation", "org.junit.jupiter:junit-jupiter");
        dependencies.add("testRuntimeOnly", "org.junit.platform:junit-platform-launcher");
    }

    private void configureCoverage(Project project) {
        project.getPluginManager().apply(JacocoPlugin.class);

        var tasks = project.getTasks();
        var report = tasks.named("jacocoTestReport", JacocoReport.class, jacoco -> {
            jacoco.dependsOn(tasks.named("test"));
            jacoco.getReports().getXml().getRequired().set(true);
            jacoco.getReports().getHtml().getRequired().set(true);
        });
        tasks.named("test", test -> test.finalizedBy(report));
        tasks.named("check", check -> check.dependsOn(report));
        // Coverage threshold (80% on ...internal packages) is not enforced yet.
    }
}
