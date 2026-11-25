package com.clingrove.build;

import org.gradle.api.Plugin;
import org.gradle.api.Project;

/**
 * Build conventions for every Clingrove platform lib.
 *
 * <p>Applied with {@code plugins { id 'com.clingrove.library' version '1.0.0-SNAPSHOT' }}.
 */
public class LibraryPlugin implements Plugin<Project> {

    @Override
    public void apply(Project project) {
        // Intentionally empty for now. Upcoming tasks fill this in:
        // - CLG-3: Java 21 toolchain, JUnit 5 test setup, main/sources/javadoc JARs
        // - CLG-4: publishing (maven-publish to Maven Local)
        // - CLG-5: SBOM generation
    }
}
