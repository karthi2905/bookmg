package com.bookmg.core.service;

import com.bookmg.core.model.User;
import com.bookmg.core.repository.CrudRepository;
import com.bookmg.core.repository.jdbc.JdbcUserRepository;

import java.util.*;

/**
 * Service managing enterprise users, directory lookups, active user sessions,
 * and email uniqueness enforcement via Set (FR1 & Day 7 requirement).
 */
public class UserService {
    private final CrudRepository<User, String> userRepository;
    private final Set<String> registeredEmails = new HashSet<>();
    private User activeUser;

    public UserService(CrudRepository<User, String> userRepository) {
        this.userRepository = userRepository;
        // Synchronize email set with existing repository entries
        for (User u : userRepository.findAll()) {
            if (u.getEmail() != null) {
                registeredEmails.add(u.getEmail().trim().toLowerCase());
            }
        }
    }

    /**
     * Registers a new user enforcing unique email via Set (FR1).
     *
     * @throws IllegalArgumentException if user is null or email already exists
     */
    public synchronized User registerUser(User user) {
        if (user == null) {
            throw new IllegalArgumentException("User cannot be null");
        }
        String normalizedEmail = user.getEmail().trim().toLowerCase();
        if (registeredEmails.contains(normalizedEmail)) {
            throw new IllegalArgumentException("User registration rejected: Email '" + user.getEmail() + "' is already registered in the system.");
        }

        registeredEmails.add(normalizedEmail);
        User saved = userRepository.save(user);

        // Set as active user if none is currently selected
        if (this.activeUser == null) {
            this.activeUser = saved;
        }
        return saved;
    }

    public Optional<User> getUserById(String id) {
        return userRepository.findById(id);
    }

    public Optional<User> getUserByEmail(String email) {
        if (email == null) return Optional.empty();
        if (userRepository instanceof JdbcUserRepository jdbcRepo) {
            return jdbcRepo.findByEmail(email);
        }
        String target = email.trim().toLowerCase();
        return userRepository.findAll().stream()
                .filter(u -> u.getEmail().trim().equalsIgnoreCase(target))
                .findFirst();
    }

    public List<User> getAllUsers() {
        return userRepository.findAll();
    }

    public Set<String> getRegisteredEmails() {
        return Collections.unmodifiableSet(registeredEmails);
    }

    public User getActiveUser() {
        return activeUser;
    }

    public void setActiveUser(User user) {
        if (user == null) {
            throw new IllegalArgumentException("Active user cannot be set to null");
        }
        this.activeUser = user;
    }

    public boolean deleteUser(String id) {
        Optional<User> opt = userRepository.findById(id);
        if (opt.isPresent()) {
            registeredEmails.remove(opt.get().getEmail().trim().toLowerCase());
            return userRepository.deleteById(id);
        }
        return false;
    }
}
