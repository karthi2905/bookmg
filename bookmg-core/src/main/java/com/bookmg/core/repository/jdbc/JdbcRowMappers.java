package com.bookmg.core.repository.jdbc;

import com.bookmg.core.model.*;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;

/**
 * Shared {@link ResultSet} mapping helpers converting relational rows into
 * polymorphic {@link User}, {@link Resource}, and {@link Booking} domain objects.
 */
final class JdbcRowMappers {

    private JdbcRowMappers() {
    }

    static User mapUser(ResultSet rs, String prefix) throws SQLException {
        String id = rs.getString(prefix + "id");
        String name = rs.getString(prefix + "name");
        String email = rs.getString(prefix + "email");
        String department = rs.getString(prefix + "department");
        Role role = Role.valueOf(rs.getString(prefix + "role"));

        User user = User.of(id, name, email, role, department);
        user.setActive(rs.getBoolean(prefix + "active"));

        Timestamp createdAt = rs.getTimestamp(prefix + "created_at");
        Timestamp updatedAt = rs.getTimestamp(prefix + "updated_at");
        if (createdAt != null) {
            user.setCreatedAt(createdAt.toLocalDateTime());
        }
        if (updatedAt != null) {
            user.setUpdatedAt(updatedAt.toLocalDateTime());
        }
        return user;
    }

    static Resource mapResource(ResultSet rs, String prefix) throws SQLException {
        String id = rs.getString(prefix + "id");
        String name = rs.getString(prefix + "name");
        ResourceType type = ResourceType.valueOf(rs.getString(prefix + "type"));
        int capacity = rs.getInt(prefix + "capacity");
        String location = rs.getString(prefix + "location");
        boolean restricted = rs.getBoolean(prefix + "restricted");
        String kind = rs.getString(prefix + "resource_kind");

        Resource resource;
        if ("MEETING_ROOM".equalsIgnoreCase(kind)) {
            String roomNumber = rs.getString(prefix + "room_number");
            boolean vcEnabled = rs.getBoolean(prefix + "video_conference_enabled");
            resource = new MeetingRoom(id, name, type, capacity, location, restricted, roomNumber, vcEnabled);
        } else if ("EQUIPMENT".equalsIgnoreCase(kind)) {
            String serialNumber = rs.getString(prefix + "serial_number");
            boolean portable = rs.getBoolean(prefix + "portable");
            resource = new Equipment(id, name, type, capacity, location, restricted, serialNumber, portable);
        } else {
            resource = new Resource(id, name, type, capacity, location, restricted);
        }

        resource.setActive(rs.getBoolean(prefix + "active"));
        Timestamp createdAt = rs.getTimestamp(prefix + "created_at");
        Timestamp updatedAt = rs.getTimestamp(prefix + "updated_at");
        if (createdAt != null) {
            resource.setCreatedAt(createdAt.toLocalDateTime());
        }
        if (updatedAt != null) {
            resource.setUpdatedAt(updatedAt.toLocalDateTime());
        }
        return resource;
    }

    static Booking mapJoinedBooking(ResultSet rs) throws SQLException {
        User user = mapUser(rs, "u_");
        Resource resource = mapResource(rs, "r_");

        String bookingId = rs.getString("b_id");
        var bookingDate = rs.getDate("b_booking_date").toLocalDate();
        var startTime = rs.getTime("b_start_time").toLocalTime();
        var endTime = rs.getTime("b_end_time").toLocalTime();
        BookingStatus status = BookingStatus.valueOf(rs.getString("b_status"));
        String purpose = rs.getString("b_purpose");
        Timestamp createdAtTs = rs.getTimestamp("b_created_at");

        Booking booking = new Booking(
                bookingId,
                user,
                resource,
                bookingDate,
                startTime,
                endTime,
                status,
                purpose,
                createdAtTs != null ? createdAtTs.toLocalDateTime() : null
        );
        booking.setRecurrenceGroupId(rs.getString("b_recurrence_group_id"));
        booking.setActive(rs.getBoolean("b_active"));

        Timestamp updatedAtTs = rs.getTimestamp("b_updated_at");
        if (updatedAtTs != null) {
            booking.setUpdatedAt(updatedAtTs.toLocalDateTime());
        }
        return booking;
    }
}
