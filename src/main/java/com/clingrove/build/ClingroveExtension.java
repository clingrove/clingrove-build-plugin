package com.clingrove.build;

import org.gradle.api.provider.Property;

/** The {@code clingrove { ... }} block of a service that applies {@code com.clingrove.service}. */
public interface ClingroveExtension {

    /**
     * Release train: the version of {@code com.clingrove:clingrove-platform-dependencies}, e.g.
     * {@code 2026.1.3}. Required.
     *
     * @return the train property
     */
    Property<String> getTrain();
}
