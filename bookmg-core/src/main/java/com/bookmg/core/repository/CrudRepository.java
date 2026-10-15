package com.bookmg.core.repository;

import java.util.List;
import java.util.Optional;

/**
 * Generic repository abstraction defining standard CRUD data access contracts (Day 9 requirement).
 *
 * @param <T>  Entity model type
 * @param <ID> Unique identifier type (typically String)
 */
public interface CrudRepository<T, ID> {

    /**
     * Saves or updates an entity in storage.
     *
     * @param entity entity instance to persist
     * @return persisted entity instance
     */
    T save(T entity);

    /**
     * Finds an entity by its unique identifier.
     *
     * @param id unique entity identifier
     * @return Optional containing the entity if found, or Optional.empty()
     */
    Optional<T> findById(ID id);

    /**
     * Retrieves all persisted entity records.
     *
     * @return list of all entities
     */
    List<T> findAll();

    /**
     * Checks if an entity exists with the specified identifier.
     *
     * @param id unique identifier
     * @return true if entity exists, false otherwise
     */
    boolean existsById(ID id);

    /**
     * Deletes an entity by its unique identifier.
     *
     * @param id unique identifier
     * @return true if deleted, false if not found
     */
    boolean deleteById(ID id);

    /**
     * Returns the total count of managed entities.
     *
     * @return entity count
     */
    long count();

    /**
     * Clears all entities from storage.
     */
    void clear();
}
