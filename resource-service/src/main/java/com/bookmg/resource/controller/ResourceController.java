package com.bookmg.resource.controller;

import com.bookmg.resource.dto.CreateResourceRequest;
import com.bookmg.resource.dto.ResourceResponse;
import com.bookmg.resource.dto.UpdateResourceRequest;
import com.bookmg.resource.model.ResourceType;
import com.bookmg.resource.service.ResourceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/v1/resources")
@RequiredArgsConstructor
@Tag(name = "Resources", description = "Endpoints for resource catalog management, filtering, and inspection")
public class ResourceController {

    private final ResourceService resourceService;

    @PostMapping
    @Operation(summary = "Create a new bookable resource (Admin/Manager only)")
    public ResponseEntity<ResourceResponse> createResource(@Valid @RequestBody CreateResourceRequest request) {
        ResourceResponse response = resourceService.createResource(request);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "Search and filter catalog resources by type, capacity, features, or keyword")
    public ResponseEntity<List<ResourceResponse>> getAllResources(
            @RequestParam(name = "type", required = false) ResourceType type,
            @RequestParam(name = "minCapacity", required = false) @Min(value = 1, message = "minCapacity must be at least 1") Integer minCapacity,
            @RequestParam(name = "restricted", required = false) Boolean restricted,
            @RequestParam(name = "activeOnly", defaultValue = "false") Boolean activeOnly,
            @RequestParam(name = "feature", required = false) String feature,
            @RequestParam(name = "search", required = false) String search
    ) {
        List<ResourceResponse> results = resourceService.searchResources(
                type, minCapacity, restricted, activeOnly, feature, search
        );
        return ResponseEntity.ok(results);
    }

    @GetMapping("/paged")
    @Operation(summary = "Paginated and sorted resource search using Spring Data Pageable")
    public ResponseEntity<Page<ResourceResponse>> getResourcesPaged(
            @RequestParam(name = "type", required = false) ResourceType type,
            @RequestParam(name = "minCapacity", required = false) @Min(value = 1, message = "minCapacity must be at least 1") Integer minCapacity,
            @RequestParam(name = "restricted", required = false) Boolean restricted,
            @RequestParam(name = "activeOnly", defaultValue = "false") Boolean activeOnly,
            @RequestParam(name = "feature", required = false) String feature,
            @RequestParam(name = "search", required = false) String search,
            @PageableDefault(size = 5, sort = "name", direction = Sort.Direction.ASC) Pageable pageable
    ) {
        return ResponseEntity.ok(
                resourceService.searchResourcesPaged(type, minCapacity, restricted, activeOnly, feature, search, pageable)
        );
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get resource metadata and features by ID")
    public ResponseEntity<ResourceResponse> getResourceById(
            @PathVariable(name = "id") @Positive(message = "Resource ID must be positive") Long id
    ) {
        ResourceResponse response = resourceService.getResourceById(id);
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update an existing resource (Admin/Manager only)")
    public ResponseEntity<ResourceResponse> updateResource(
            @PathVariable(name = "id") @Positive(message = "Resource ID must be positive") Long id,
            @Valid @RequestBody UpdateResourceRequest request
    ) {
        ResourceResponse response = resourceService.updateResource(id, request);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Deactivate (soft-delete) a resource (Admin/Manager only)")
    public ResponseEntity<Void> deleteResource(
            @PathVariable(name = "id") @Positive(message = "Resource ID must be positive") Long id
    ) {
        resourceService.deleteResource(id);
        return ResponseEntity.noContent().build();
    }
}
