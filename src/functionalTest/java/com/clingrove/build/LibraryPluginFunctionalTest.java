package com.clingrove.build;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.xml.parsers.DocumentBuilderFactory;

import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Drives real Gradle builds of a fixture lib that applies {@code com.clingrove.library}.
 * dependencyCheckAnalyze is deliberately not run here (network, slow).
 */
class LibraryPluginFunctionalTest {

    private static final String ARTIFACT = LibFixture.NAME + "-" + LibFixture.VERSION;

    @TempDir
    Path projectDir;

    @Test
    void minimalLibBuildsMainSourcesAndJavadocJars() {
        LibFixture lib = new LibFixture(projectDir);

        BuildResult result = lib.runner("build").build();

        assertEquals(TaskOutcome.SUCCESS, result.task(":build").getOutcome());
        for (String suffix : new String[] {".jar", "-sources.jar", "-javadoc.jar"}) {
            assertTrue(Files.isRegularFile(lib.file("build/libs/" + ARTIFACT + suffix)), "missing " + ARTIFACT + suffix);
        }
    }

    @Test
    void compilesWithJava21Toolchain() throws IOException {
        LibFixture lib = new LibFixture(projectDir);

        lib.runner("compileJava").build();

        byte[] classFile = Files.readAllBytes(lib.file("build/classes/java/main/demo/Greeter.class"));
        int major = ((classFile[6] & 0xFF) << 8) | (classFile[7] & 0xFF);
        assertEquals(65, major, "class file major version (65 = Java 21)");
    }

    @Test
    void runsJUnit5TestsAndFailsOnFailingTest() {
        LibFixture lib = new LibFixture(projectDir);

        lib.runner("test").build();
        assertTrue(Files.isRegularFile(lib.file("build/test-results/test/TEST-demo.GreeterTest.xml")));

        lib.write("src/test/java/demo/FailingTest.java", """
                package demo;

                import static org.junit.jupiter.api.Assertions.fail;

                import org.junit.jupiter.api.Test;

                class FailingTest {
                    @Test
                    void fails() {
                        fail("expected failure");
                    }
                }
                """);
        BuildResult failed = lib.runner("test").buildAndFail();

        assertEquals(TaskOutcome.FAILED, failed.task(":test").getOutcome());
        assertTrue(failed.getOutput().contains("FailingTest"), failed.getOutput());
    }

    @Test
    void compilerWarningFailsCompileJava() {
        LibFixture lib = new LibFixture(projectDir).write("src/main/java/demo/Raw.java", """
                package demo;

                import java.util.ArrayList;
                import java.util.List;

                /** Uses a raw type on purpose. */
                public class Raw {
                    /** @return a raw list */
                    public List items() {
                        return new ArrayList();
                    }
                }
                """);

        BuildResult result = lib.runner("compileJava").buildAndFail();

        assertEquals(TaskOutcome.FAILED, result.task(":compileJava").getOutcome());
        assertTrue(result.getOutput().contains("warnings found and -Werror specified"), result.getOutput());
    }

    @Test
    void publishesToMavenLocalWithPomAndSbom() throws Exception {
        LibFixture lib = new LibFixture(projectDir);
        Path repo = projectDir.resolve("m2");

        lib.runner("publishToMavenLocal", "-Dmaven.repo.local=" + repo).build();

        Path published = repo.resolve("com/clingrove/" + LibFixture.NAME + "/" + LibFixture.VERSION);
        for (String suffix : new String[] {".jar", "-sources.jar", "-javadoc.jar", ".pom", "-cyclonedx.json"}) {
            assertTrue(Files.isRegularFile(published.resolve(ARTIFACT + suffix)), "missing " + ARTIFACT + suffix);
        }
        Element pom = parseXml(published.resolve(ARTIFACT + ".pom"));
        String repoUrl = "https://github.com/clingrove/" + LibFixture.NAME;
        assertEquals(repoUrl, childText(pom, "url"), "project <url>");
        Element scm = child(pom, "scm");
        assertEquals(repoUrl, childText(scm, "url"), "scm <url>");
        assertEquals("scm:git:" + repoUrl + ".git", childText(scm, "connection"), "scm <connection>");
        Element license = child(child(pom, "licenses"), "license");
        assertEquals("Apache-2.0", childText(license, "name"), "licence <name>");
    }

    private static Element parseXml(Path file) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        return factory.newDocumentBuilder().parse(file.toFile()).getDocumentElement();
    }

    /** Direct child element by name (so the project's {@code <url>} is not confused with {@code <scm><url>}). */
    private static Element child(Element parent, String name) {
        NodeList nodes = parent.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            if (nodes.item(i) instanceof Element element && element.getTagName().equals(name)) {
                return element;
            }
        }
        throw new AssertionError("<" + parent.getTagName() + "> has no <" + name + ">");
    }

    private static String childText(Element parent, String name) {
        return child(parent, name).getTextContent().trim();
    }

    @Test
    void gitHubPackagesOnlyWhenEnabled() {
        LibFixture lib = new LibFixture(projectDir);
        String gitHubTask = "publishMavenJavaPublicationToGitHubPackagesRepository";

        String byDefault = lib.runner("tasks", "--all").build().getOutput();
        assertFalse(byDefault.contains(gitHubTask), byDefault);

        String enabled = lib.runner("tasks", "--all",
                "-Pclingrove.publish.github=true", "-Pgpr.user=someone", "-Pgpr.key=not-a-real-key")
                .build().getOutput();
        assertTrue(enabled.contains(gitHubTask), enabled);
    }

    @Test
    void buildWritesSbomWithRuntimeDependency() {
        LibFixture lib = new LibFixture(projectDir).withImplementation("org.apache.commons:commons-lang3:3.20.0");

        lib.runner("build").build();

        String sbom = lib.read("build/reports/cyclonedx/" + ARTIFACT + "-cyclonedx.json");
        assertTrue(sbom.contains("\"bomFormat\" : \"CycloneDX\"") || sbom.contains("\"bomFormat\":\"CycloneDX\""), sbom);
        assertTrue(sbom.contains("pkg:maven/org.apache.commons/commons-lang3@3.20.0"), sbom);
        assertFalse(sbom.contains("junit-jupiter"), "test dependencies must not be in the SBOM");
    }

    @Test
    void missingDescriptionFailsPublishingWithClearMessage() {
        LibFixture lib = new LibFixture(projectDir).withoutDescription();

        BuildResult result = lib.runner("publishToMavenLocal", "-Dmaven.repo.local=" + projectDir.resolve("m2"))
                .buildAndFail();

        assertTrue(result.getOutput().contains("Project '" + LibFixture.NAME + "' has no description"),
                result.getOutput());
    }
}
