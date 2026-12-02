package com.clingrove.build;

import java.util.List;

import org.gradle.api.GradleException;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.artifacts.dsl.DependencyHandler;
import org.gradle.api.artifacts.dsl.RepositoryHandler;
import org.gradle.api.plugins.JavaPlugin;
import org.gradle.api.plugins.JavaPluginExtension;
import org.gradle.api.provider.Provider;
import org.gradle.api.provider.ProviderFactory;
import org.gradle.api.tasks.testing.Test;
import org.gradle.jvm.toolchain.JavaLanguageVersion;
import org.gradle.testing.jacoco.plugins.JacocoPlugin;
import org.gradle.testing.jacoco.tasks.JacocoReport;
import org.springframework.boot.gradle.dsl.SpringBootExtension;
import org.springframework.boot.gradle.plugin.SpringBootPlugin;
import org.springframework.boot.gradle.tasks.bundling.BootJar;

/**
 * Build conventions for every Clingrove service (a Spring Boot application).
 *
 * <p>Applied with {@code plugins { id 'com.clingrove.service' version '1.1.0' }} plus
 * {@code clingrove { train = '2026.1.3' }}. Services ship Docker images, so nothing is published
 * to GitHub Packages. Each concern lives in its own method.
 */
public class ServicePlugin implements Plugin<Project> {

    /** Java language version every service compiles and tests with. */
    static final int JAVA_VERSION = 21;

    static final String EXTENSION_NAME = "clingrove";

    /** Version set (BOM) of the Clingrove libs; it does not import the Spring Boot BOM. */
    static final String VERSION_SET = "com.clingrove:clingrove-platform-dependencies";

    /** Fixed file name, so the Dockerfile does not depend on the service's name or version. */
    static final String BOOT_JAR_NAME = "app.jar";

    /** Repos whose GitHub Packages a service may read: the version set and every lib in it. */
    static final List<String> CLINGROVE_PACKAGES = List.of(
            "clingrove-platform-dependencies",
            "clingrove-platform-core",
            "clingrove-platform-error",
            "clingrove-platform-http",
            "clingrove-platform-messaging",
            "clingrove-platform-data",
            "clingrove-platform-audit",
            "clingrove-platform-test");

    @Override
    public void apply(Project project) {
        project.getPluginManager().apply(JavaPlugin.class);
        project.getPluginManager().apply(SpringBootPlugin.class);

        configureJava(project);
        configureRepositories(project);
        configureDependencies(project);
        configureTests(project);
        configureCoverage(project);
        configureJars(project);
    }

    private void configureJava(Project project) {
        JavaPluginExtension java = project.getExtensions().getByType(JavaPluginExtension.class);
        java.getToolchain().getLanguageVersion().set(JavaLanguageVersion.of(JAVA_VERSION));
    }

    private void configureRepositories(Project project) {
        ProviderFactory providers = project.getProviders();
        Provider<String> user = providers.gradleProperty("gpr.user")
                .orElse(providers.environmentVariable("GITHUB_ACTOR"));
        Provider<String> key = providers.gradleProperty("gpr.key")
                .orElse(providers.environmentVariable("GITHUB_TOKEN"));

        RepositoryHandler repositories = project.getRepositories();
        repositories.mavenCentral();
        for (String name : CLINGROVE_PACKAGES) {
            repositories.maven(repository -> {
                repository.setName(name);
                repository.setUrl("https://maven.pkg.github.com/clingrove/" + name);
                // Not get(): missing credentials only matter when a clingrove lib is resolved.
                repository.credentials(credentials -> {
                    credentials.setUsername(user.getOrNull());
                    credentials.setPassword(key.getOrNull());
                });
                repository.content(content -> content.includeGroup("com.clingrove"));
            });
        }
    }

    private void configureDependencies(Project project) {
        ClingroveExtension clingrove = project.getExtensions().create(EXTENSION_NAME, ClingroveExtension.class);
        DependencyHandler dependencies = project.getDependencies();

        // Gradle 9 no longer adds the launcher itself; the version comes from the Boot BOM.
        dependencies.add("testRuntimeOnly", "org.junit.platform:junit-platform-launcher");

        // The train is set in the service's build.gradle after the plugin is applied.
        project.afterEvaluate(evaluated -> {
            String train = clingrove.getTrain().getOrElse("").trim();
            if (train.isEmpty()) {
                throw new GradleException("clingrove.train is required: set clingrove { train = '<train>' } in "
                        + "build.gradle (a version of " + VERSION_SET + ").");
            }
            for (String configuration : List.of("implementation", "testImplementation")) {
                dependencies.add(configuration, dependencies.platform(VERSION_SET + ":" + train));
                dependencies.add(configuration, dependencies.platform(SpringBootPlugin.BOM_COORDINATES));
            }
        });
    }

    private void configureTests(Project project) {
        project.getTasks().withType(Test.class).configureEach(Test::useJUnitPlatform);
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
    }

    private void configureJars(Project project) {
        project.getTasks().named(SpringBootPlugin.BOOT_JAR_TASK_NAME, BootJar.class, bootJar -> {
            bootJar.getArchiveFileName().set(BOOT_JAR_NAME);
            bootJar.layered(layered -> layered.getEnabled().set(true));
        });
        // One runnable jar only; no plain jar next to it.
        project.getTasks().named(JavaPlugin.JAR_TASK_NAME, jar -> jar.setEnabled(false));

        project.getExtensions().getByType(SpringBootExtension.class).buildInfo();
    }
}
