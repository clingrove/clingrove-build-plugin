package com.clingrove.build;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.cyclonedx.gradle.CyclonedxDirectTask;
import org.gradle.api.GradleException;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.artifacts.dsl.DependencyHandler;
import org.gradle.api.file.RegularFile;
import org.gradle.api.plugins.JavaLibraryPlugin;
import org.gradle.api.plugins.JavaPluginExtension;
import org.gradle.api.provider.Provider;
import org.gradle.api.publish.PublishingExtension;
import org.gradle.api.publish.maven.MavenPublication;
import org.gradle.api.publish.maven.plugins.MavenPublishPlugin;
import org.gradle.api.publish.maven.tasks.GenerateMavenPom;
import org.gradle.api.tasks.TaskProvider;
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
 * Each concern lives in its own method.
 */
public class LibraryPlugin implements Plugin<Project> {

    /** Java language version every lib compiles and tests with. */
    static final int JAVA_VERSION = 21;

    /** JUnit 5 BOM version added to every lib's test classpath. Change it here only. */
    static final String JUNIT_VERSION = "5.14.4";

    static final List<String> COMPILER_ARGS = List.of("-parameters", "-Xlint:all", "-Werror");

    /** GitHub organization that hosts every lib repo. */
    static final String GITHUB_ORG_URL = "https://github.com/clingrove";

    /** Name of the publication every lib publishes. */
    static final String PUBLICATION_NAME = "mavenJava";

    /** Name of the (opt-in) GitHub Packages repository. */
    static final String GITHUB_PACKAGES_REPOSITORY = "GitHubPackages";

    /** Gradle property that turns on publishing to GitHub Packages. Off by default. */
    static final String PUBLISH_GITHUB_PROPERTY = "clingrove.publish.github";

    static final String CYCLONEDX_PLUGIN_ID = "org.cyclonedx.bom";

    /** CycloneDX task that writes the SBOM of one lib (as opposed to the aggregate task). */
    static final String SBOM_TASK = "cyclonedxDirectBom";

    private static final String ENCODING = StandardCharsets.UTF_8.name();

    @Override
    public void apply(Project project) {
        project.getPluginManager().apply(JavaLibraryPlugin.class);

        configureJava(project);
        configureCompile(project);
        configureJavadoc(project);
        configureTests(project);
        configureCoverage(project);
        configurePublishing(project);
        configureSbom(project);
        // TODO(CLG-5 follow-up): dependency vulnerability scan (OWASP dependency-check, fail on
        // CVSS >= 7.0). Deferred: dependency-check 13 needs an NVD API key to run.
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

    private void configurePublishing(Project project) {
        project.getPluginManager().apply(MavenPublishPlugin.class);

        String name = project.getName();
        String repoUrl = GITHUB_ORG_URL + "/" + name;
        Provider<String> description = project.provider(project::getDescription);

        PublishingExtension publishing = project.getExtensions().getByType(PublishingExtension.class);
        publishing.getPublications().register(PUBLICATION_NAME, MavenPublication.class, publication -> {
            publication.from(project.getComponents().getByName("java"));
            publication.pom(pom -> {
                pom.getName().set(name);
                pom.getDescription().set(description);
                pom.getUrl().set(repoUrl);
                pom.licenses(licenses -> licenses.license(license -> {
                    license.getName().set("Apache-2.0");
                    license.getUrl().set("https://www.apache.org/licenses/LICENSE-2.0");
                }));
                pom.organization(organization -> {
                    organization.getName().set("Clingrove");
                    organization.getUrl().set(GITHUB_ORG_URL);
                });
                pom.scm(scm -> {
                    scm.getUrl().set(repoUrl);
                    scm.getConnection().set("scm:git:" + repoUrl + ".git");
                    scm.getDeveloperConnection().set("scm:git:" + repoUrl + ".git");
                });
            });
        });

        // A lib sets its description in build.gradle after the plugin is applied,
        // so check it when the POM is generated, not at apply time.
        project.getTasks().withType(GenerateMavenPom.class).configureEach(pom -> pom.doFirst(task -> {
            String value = description.getOrNull();
            if (value == null || value.isBlank()) {
                throw new GradleException("Project '" + name + "' has no description. Set "
                        + "description = '...' in build.gradle; it is required for the published POM.");
            }
        }));

        if (Boolean.parseBoolean(String.valueOf(project.findProperty(PUBLISH_GITHUB_PROPERTY)))) {
            addGitHubPackages(project, publishing, name);
        }
    }

    private void addGitHubPackages(Project project, PublishingExtension publishing, String name) {
        String user = firstNonBlank(System.getenv("GITHUB_ACTOR"), project.findProperty("gpr.user"));
        String key = firstNonBlank(System.getenv("GITHUB_TOKEN"), project.findProperty("gpr.key"));
        if (user == null || key == null) {
            throw new GradleException("-P" + PUBLISH_GITHUB_PROPERTY + "=true is set but no GitHub "
                    + "Packages credentials were found. Set env GITHUB_ACTOR/GITHUB_TOKEN, or "
                    + "gpr.user/gpr.key in ~/.gradle/gradle.properties (never in the repo).");
        }
        publishing.getRepositories().maven(repository -> {
            repository.setName(GITHUB_PACKAGES_REPOSITORY);
            repository.setUrl("https://maven.pkg.github.com/clingrove/" + name);
            repository.credentials(credentials -> {
                credentials.setUsername(user);
                credentials.setPassword(key);
            });
        });
    }

    private void configureSbom(Project project) {
        project.getPluginManager().apply(CYCLONEDX_PLUGIN_ID);

        // Version is set in the lib's build.gradle after the plugin is applied, so resolve it lazily.
        Provider<RegularFile> sbomFile = project.getLayout().getBuildDirectory().file(project.provider(
                () -> "reports/cyclonedx/" + project.getName() + "-" + project.getVersion() + "-cyclonedx.json"));

        TaskProvider<CyclonedxDirectTask> sbom = project.getTasks()
                .named(SBOM_TASK, CyclonedxDirectTask.class, task -> {
                    task.getIncludeConfigs().set(List.of("runtimeClasspath"));
                    task.getJsonOutput().set(sbomFile);
                    // JSON only: CycloneDX sets bom.xml as a convention, so clear both.
                    task.getXmlOutput().convention((RegularFile) null);
                    task.getXmlOutput().unset();
                });
        project.getTasks().named("build", build -> build.dependsOn(sbom));

        project.getExtensions().getByType(PublishingExtension.class).getPublications()
                .withType(MavenPublication.class)
                .matching(publication -> publication.getName().equals(PUBLICATION_NAME))
                .configureEach(publication -> publication.artifact(
                        sbom.flatMap(CyclonedxDirectTask::getJsonOutput), artifact -> {
                            artifact.setClassifier("cyclonedx");
                            artifact.setExtension("json");
                        }));
    }

    private static String firstNonBlank(Object... values) {
        for (Object value : values) {
            if (value != null && !value.toString().isBlank()) {
                return value.toString();
            }
        }
        return null;
    }
}
