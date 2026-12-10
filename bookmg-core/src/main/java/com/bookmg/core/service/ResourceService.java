package com.bookmg.core.service;

import com.bookmg.core.exception.ResourceNotFoundException;
import com.bookmg.core.exception.UnauthorizedBookingException;
import com.bookmg.core.model.Resource;
import com.bookmg.core.model.ResourceType;
import com.bookmg.core.model.Role;
import com.bookmg.core.model.User;
import com.bookmg.core.repository.CrudRepository;
import com.bookmg.core.repository.jdbc.JdbcResourceRepository;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Service managing resource catalog, administrative asset creation/deletion (FR2),
 * and dynamic multi-criteria search filtering (FR3 & Day 7 requirement).
 */
public class ResourceService {
    private final CrudRepository<Resource, String> resourceRepository;

    public ResourceService(CrudRepository<Resource, String> resourceRepository) {
        this.resourceRepository = resourceRepository;
    }

    /**
     * Internal/System addition of a resource (e.g., seeding).
     */
    public Resource addResource(Resource resource) {
        if (resource == null) {
            throw new IllegalArgumentException("Resource cannot be null");
        }
        return resourceRepository.save(resource);
    }

    /**
     * Administrative asset creation enforcing ROLE_ADMIN access control (FR2).
     */
    public Resource addResource(Resource resource, User actingUser) {
        if (actingUser == null || actingUser.getRole() != Role.ROLE_ADMIN) {
            throw new UnauthorizedBookingException(
                    (actingUser != null ? actingUser.getId() : "ANONYMOUS"),
                    "ROLE_ADMIN",
                    "Administrative catalog modification requires ROLE_ADMIN authority."
            );
        }
        return addResource(resource);
    }

    /**
     * Administrative resource decommissioning (FR2).
     */
    public boolean deleteResource(String id, User actingUser) {
        if (actingUser == null || actingUser.getRole() != Role.ROLE_ADMIN) {
            throw new UnauthorizedBookingException(
                    (actingUser != null ? actingUser.getId() : "ANONYMOUS"),
                    "ROLE_ADMIN",
                    "Decommissioning resources requires ROLE_ADMIN authority."
            );
        }
        if (!resourceRepository.existsById(id)) {
            throw new ResourceNotFoundException(id);
        }
        return resourceRepository.deleteById(id);
    }

    public Resource getResourceById(String id) {
        return resourceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(id));
    }

    public List<Resource> getAllResources() {
        return resourceRepository.findAll();
    }

    /**
     * Returns unique locations across the entire resource inventory using Set (Day 7).
     */
    public Set<String> getUniqueLocations() {
        if (resourceRepository instanceof JdbcResourceRepository jdbcRepo) {
            return jdbcRepo.findUniqueLocations();
        }
        return resourceRepository.findAll().stream()
                .map(Resource::getLocation)
                .collect(Collectors.toCollection(TreeSet::new));
    }

    /**
     * Returns unique resource types in catalog using Set (Day 7).
     */
    public Set<ResourceType> getUniqueResourceTypes() {
        return resourceRepository.findAll().stream()
                .map(Resource::getType)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(ResourceType.class)));
    }

    /**
     * Dynamic multi-criteria search and filtering (FR3).
     *
     * @param type             optional filter by ResourceType
     * @param minCapacity      optional minimum room/equipment capacity
     * @param locationKeyword  optional substring match in location or campus
     * @param restrictedOnly   optional flag to filter restricted or open assets
     * @return List of matching resources
     */
    public List<Resource> searchResources(ResourceType type, Integer minCapacity,
                                          String locationKeyword, Boolean restrictedOnly) {
        if (resourceRepository instanceof JdbcResourceRepository jdbcRepo) {
            return jdbcRepo.searchResources(type, minCapacity, locationKeyword, restrictedOnly);
        }
        return resourceRepository.findAll().stream()
                .filter(r -> type == null || r.getType() == type)
                .filter(r -> minCapacity == null || r.getCapacity() >= minCapacity)
                .filter(r -> locationKeyword == null || locationKeyword.trim().isEmpty() ||
                        r.getLocation().toLowerCase().contains(locationKeyword.trim().toLowerCase()) ||
                        r.getName().toLowerCase().contains(locationKeyword.trim().toLowerCase()))
                .filter(r -> restrictedOnly == null || r.isRestricted() == restrictedOnly)
                .collect(Collectors.toList());
    }
}
