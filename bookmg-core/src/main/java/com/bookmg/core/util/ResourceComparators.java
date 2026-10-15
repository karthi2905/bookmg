package com.bookmg.core.util;

import com.bookmg.core.model.Resource;

import java.util.Comparator;

/**
 * Standard comparators for Resource entities (Day 8 requirement).
 */
public final class ResourceComparators {

    private ResourceComparators() {}

    /**
     * Comparator 1: Sorts resources by capacity descending (largest facilities first),
     * with secondary alphabetical tie-breaking on resource name.
     */
    public static final Comparator<Resource> BY_CAPACITY_DESC_THEN_NAME =
            Comparator.comparing(Resource::getCapacity, Comparator.reverseOrder())
                    .thenComparing(Resource::getName);

    /**
     * Sorts resources by physical location alphabetically, then by name.
     */
    public static final Comparator<Resource> BY_LOCATION_THEN_NAME =
            Comparator.comparing(Resource::getLocation)
                    .thenComparing(Resource::getName);
}
