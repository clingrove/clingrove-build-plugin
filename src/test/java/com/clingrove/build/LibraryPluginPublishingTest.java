package com.clingrove.build;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.Map;

import org.gradle.api.Project;
import org.gradle.api.artifacts.repositories.MavenArtifactRepository;
import org.gradle.api.publish.PublishingExtension;
import org.gradle.api.publish.maven.MavenPublication;
import org.gradle.api.publish.maven.internal.publication.MavenPomInternal;
import org.gradle.testfixtures.ProjectBuilder;
import org.junit.jupiter.api.Test;

class LibraryPluginPublishingTest {

    private static final String NAME = "demo-lib";
    private static final String REPO_URL = "https://github.com/clingrove/" + NAME;

    private static Project projectWith(Map<String, String> properties) {
        Project project = ProjectBuilder.builder().withName(NAME).build();
        properties.forEach(project.getExtensions().getExtraProperties()::set);
        project.getPluginManager().apply("com.clingrove.library");
        return project;
    }

    private static PublishingExtension publishing(Project project) {
        return project.getExtensions().getByType(PublishingExtension.class);
    }

    @Test
    void appliesMavenPublishAndCreatesMavenJavaPublication() {
        Project project = projectWith(Map.of());

        assertTrue(project.getPluginManager().hasPlugin("maven-publish"));
        assertNotNull(publishing(project).getPublications().findByName("mavenJava"));
    }

    @Test
    void pomPointsToTheLibRepoOnGitHub() {
        Project project = projectWith(Map.of());
        MavenPublication publication =
                (MavenPublication) publishing(project).getPublications().getByName("mavenJava");
        // MavenPom has no public getters for scm/licences; the internal view is read-only here.
        MavenPomInternal pom = (MavenPomInternal) publication.getPom();

        assertEquals(NAME, pom.getName().get());
        assertEquals(REPO_URL, pom.getUrl().get());
        assertEquals(REPO_URL, pom.getScm().getUrl().get());
        assertEquals("Apache-2.0", pom.getLicenses().get(0).getName().get());
        assertEquals("Clingrove", pom.getOrganization().getName().get());
    }

    @Test
    void noGitHubPackagesRepositoryByDefault() {
        Project project = projectWith(Map.of());

        assertNull(publishing(project).getRepositories().findByName("GitHubPackages"));
        assertTrue(publishing(project).getRepositories().isEmpty());
    }

    @Test
    void gitHubPackagesRepositoryWhenEnabledWithCredentials() {
        Project project = projectWith(Map.of(
                "clingrove.publish.github", "true",
                "gpr.user", "someone",
                "gpr.key", "not-a-real-key"));

        var repository = (MavenArtifactRepository)
                publishing(project).getRepositories().findByName("GitHubPackages");
        assertNotNull(repository);
        assertEquals("https://maven.pkg.github.com/clingrove/" + NAME, repository.getUrl().toString());
    }

    @Test
    void enabledWithoutCredentialsFailsWithClearMessage() {
        assumeTrue(System.getenv("GITHUB_ACTOR") == null && System.getenv("GITHUB_TOKEN") == null,
                "GitHub credentials present in the environment");

        Exception error = assertThrows(Exception.class,
                () -> projectWith(Map.of("clingrove.publish.github", "true")));

        Throwable root = error;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        assertTrue(root.getMessage().contains("no GitHub Packages credentials"), root::getMessage);
    }
}
