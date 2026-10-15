package com.bookmg.core.repository;

import com.bookmg.core.model.BaseEntity;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Generic in-memory repository implementing CrudRepository<T, String> (Day 9 requirement).
 * Reusable for all domain entities extending BaseEntity (User, Resource, Booking).
 *
 * @param <T> Entity type extending BaseEntity
 */
public class InMemoryRepository<T extends BaseEntity> implements CrudRepository<T, String> {
    private final Map<String, T> storage = new ConcurrentHashMap<>();

    @Override
    public T save(T entity) {
        if (entity == null) {
            throw new IllegalArgumentException("Entity cannot be null");
        }
        storage.put(entity.getId(), entity);
        return entity;
    }

    @Override
    public Optional<T> findById(String id) {
        if (id == null) return Optional.empty();
        return Optional.ofNullable(storage.get(id.trim()));
    }

    @Override
    public List<T> findAll() {
        return new ArrayList<>(storage.values());
    }

    @Override
    public boolean existsById(String id) {
        if (id == null) return false;
        return storage.containsKey(id.trim());
    }

    @Override
    public boolean deleteById(String id) {
        if (id == null) return false;
        return storage.remove(id.trim()) != null;
    }

    @Override
    public long count() {
        return storage.size();
    }

    @Override
    public void clear() {
        storage.clear();
    }
}
