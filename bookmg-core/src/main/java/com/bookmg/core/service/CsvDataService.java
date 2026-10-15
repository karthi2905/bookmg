package com.bookmg.core.service;

import com.bookmg.core.exception.CsvParseException;
import com.bookmg.core.model.*;
import com.bookmg.core.repository.CrudRepository;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Service loading enterprise seed data from CSV files using try-with-resources (Day 9 requirement).
 * Guarantees proper stream disposal and provides context-rich line-number error reporting via CsvParseException.
 */
public class CsvDataService {

    /**
     * Reads users from a CSV file into a List<User>.
     * Expected format: id,name,email,department,role
     */
    public List<User> loadUsersFromCsv(Path csvPath) throws IOException, CsvParseException {
        if (!Files.exists(csvPath)) {
            throw new IOException("Users CSV file not found at: " + csvPath.toAbsolutePath());
        }

        List<User> users = new ArrayList<>();
        String filePathStr = csvPath.toString();

        try (BufferedReader reader = Files.newBufferedReader(csvPath, StandardCharsets.UTF_8)) {
            String line = reader.readLine();
            int lineNumber = 1;

            if (line == null) {
                return users;
            }

            // Header validation
            String header = line.trim().toLowerCase();
            if (!header.contains("id") || !header.contains("name") || !header.contains("email") || !header.contains("role")) {
                throw new CsvParseException(lineNumber, filePathStr,
                        "Invalid user CSV header. Expected: id,name,email,department,role");
            }

            while ((line = reader.readLine()) != null) {
                lineNumber++;
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }

                String[] tokens = trimmed.split(",", -1);
                if (tokens.length < 5) {
                    throw new CsvParseException(lineNumber, filePathStr,
                            "Insufficient columns. Expected 5 (id,name,email,department,role), got " + tokens.length);
                }

                String id = tokens[0].trim();
                String name = tokens[1].trim();
                String email = tokens[2].trim();
                String department = tokens[3].trim();
                String roleStr = tokens[4].trim().toUpperCase();

                if (id.isEmpty() || name.isEmpty() || email.isEmpty() || department.isEmpty() || roleStr.isEmpty()) {
                    throw new CsvParseException(lineNumber, filePathStr, "User record contains blank mandatory fields");
                }

                Role role;
                try {
                    if (roleStr.startsWith("ROLE_")) {
                        role = Role.valueOf(roleStr);
                    } else {
                        role = Role.valueOf("ROLE_" + roleStr);
                    }
                } catch (IllegalArgumentException e) {
                    throw new CsvParseException(lineNumber, filePathStr, "Invalid user role: '" + roleStr + "'", e);
                }

                User user = User.of(id, name, email, role, department);
                users.add(user);
            }
        }

        return users;
    }

    /**
     * Reads resources from a CSV file into a List<Resource>.
     * Expected format: id,name,type,capacity,location,restricted,detail1,detail2
     */
    public List<Resource> loadResourcesFromCsv(Path csvPath) throws IOException, CsvParseException {
        if (!Files.exists(csvPath)) {
            throw new IOException("Resources CSV file not found at: " + csvPath.toAbsolutePath());
        }

        List<Resource> resources = new ArrayList<>();
        String filePathStr = csvPath.toString();

        try (BufferedReader reader = Files.newBufferedReader(csvPath, StandardCharsets.UTF_8)) {
            String line = reader.readLine();
            int lineNumber = 1;

            if (line == null) {
                return resources;
            }

            // Header validation
            String header = line.trim().toLowerCase();
            if (!header.contains("id") || !header.contains("name") || !header.contains("type") || !header.contains("capacity")) {
                throw new CsvParseException(lineNumber, filePathStr,
                        "Invalid resource CSV header. Expected: id,name,type,capacity,location,restricted,detail1,detail2");
            }

            while ((line = reader.readLine()) != null) {
                lineNumber++;
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }

                String[] tokens = trimmed.split(",", -1);
                if (tokens.length < 6) {
                    throw new CsvParseException(lineNumber, filePathStr,
                            "Insufficient columns. Expected at least 6 columns, got " + tokens.length);
                }

                String id = tokens[0].trim();
                String name = tokens[1].trim();
                String typeStr = tokens[2].trim().toUpperCase();
                String capStr = tokens[3].trim();
                String location = tokens[4].trim();
                String restrictedStr = tokens[5].trim();
                String detail1 = tokens.length > 6 ? tokens[6].trim() : "";
                String detail2 = tokens.length > 7 ? tokens[7].trim() : "";

                if (id.isEmpty() || name.isEmpty() || typeStr.isEmpty() || capStr.isEmpty() || location.isEmpty()) {
                    throw new CsvParseException(lineNumber, filePathStr, "Resource record contains blank mandatory fields");
                }

                ResourceType type;
                try {
                    type = ResourceType.valueOf(typeStr);
                } catch (IllegalArgumentException e) {
                    throw new CsvParseException(lineNumber, filePathStr, "Invalid resource type: '" + typeStr + "'", e);
                }

                int capacity;
                try {
                    capacity = Integer.parseInt(capStr);
                    if (capacity <= 0) {
                        throw new NumberFormatException("Capacity must be positive");
                    }
                } catch (NumberFormatException e) {
                    throw new CsvParseException(lineNumber, filePathStr, "Invalid capacity: '" + capStr + "'", e);
                }

                boolean restricted = Boolean.parseBoolean(restrictedStr);

                Resource res;
                if (type == ResourceType.MEETING_ROOM || type == ResourceType.CONFERENCE_ROOM) {
                    String roomNumber = !detail1.isEmpty() ? detail1 : "N/A";
                    boolean hasVideo = Boolean.parseBoolean(detail2);
                    res = new MeetingRoom(id, name, type, capacity, location, restricted, roomNumber, hasVideo);
                } else if (type == ResourceType.AV_EQUIPMENT) {
                    String serialNumber = !detail1.isEmpty() ? detail1 : "SN-" + id;
                    boolean portable = !detail2.isEmpty() ? Boolean.parseBoolean(detail2) : true;
                    res = new Equipment(id, name, type, capacity, location, restricted, serialNumber, portable);
                } else {
                    res = new Resource(id, name, type, capacity, location, restricted);
                }

                resources.add(res);
            }
        }

        return resources;
    }

    /**
     * Seeds users and resources into the respective generic repositories.
     */
    public int seedRepositoriesFromCsv(Path usersCsv, Path resourcesCsv,
                                       CrudRepository<User, String> userRepo,
                                       CrudRepository<Resource, String> resourceRepo)
            throws IOException, CsvParseException {

        List<User> users = loadUsersFromCsv(usersCsv);
        for (User u : users) {
            userRepo.save(u);
        }

        List<Resource> resources = loadResourcesFromCsv(resourcesCsv);
        for (Resource r : resources) {
            resourceRepo.save(r);
        }

        return users.size() + resources.size();
    }
}
