package ru.nmasalkin.backenddevelopment.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.nmasalkin.backenddevelopment.entity.MedicationSchedule;
import ru.nmasalkin.backenddevelopment.entity.User;

import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import java.util.Map;

/**
 * Two schemas shipped in the monolith: Hibernate JSONB and the SQL bootstrap's
 * PostgreSQL arrays. Select the matching static SQL once, without rewriting either.
 */
@Repository
public class MedicationScheduleRepository {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final String select;
    private final String insert;
    private final String update;

    public MedicationScheduleRepository(JdbcTemplate db, ObjectMapper json) {
        this.db = db;
        this.json = json;
        var columns = db.queryForList("""
                SELECT column_name FROM information_schema.columns
                WHERE table_schema = current_schema() AND table_name = 'medication_schedule'
                """, String.class);
        boolean legacy = columns.containsAll(List.of("scheduled_days", "scheduled_times"));
        boolean standard = columns.containsAll(List.of("scheduled_day", "scheduled_time"));
        if (!legacy && !standard) {
            throw new IllegalStateException("Unsupported medication_schedule columns");
        }
        String fields = "scheduled_day, scheduled_time";
        String values = "cast(:days as jsonb), cast(:times as jsonb)";
        String dayRead = "to_json(scheduled_day)";
        String timeRead = "to_json(scheduled_time)";
        if (legacy) {
            String arrayValues = "ARRAY(SELECT jsonb_array_elements_text(cast(:days as jsonb))::int), "
                    + "ARRAY(SELECT jsonb_array_elements_text(cast(:times as jsonb))::time)";
            fields = (standard ? fields + ", " : "") + "scheduled_days, scheduled_times";
            values = (standard ? values + ", " : "") + arrayValues;
            // A legacy deployment with Hibernate update can contain both pairs.
            // Keep both representations in sync, and read rows missing JSONB.
            dayRead = standard ? "coalesce(to_json(scheduled_day), to_json(scheduled_days))" : "to_json(scheduled_days)";
            timeRead = standard ? "coalesce(to_json(scheduled_time), to_json(scheduled_times))" : "to_json(scheduled_times)";
        }
        select = "SELECT id, medication_name, " + dayRead + ", " + timeRead
                + " FROM medication_schedule WHERE user_id = ?";
        insert = "INSERT INTO medication_schedule(medication_name, " + fields
                + ", id, user_id) VALUES (:name, " + values + ", :id, :owner)";
        update = "UPDATE medication_schedule SET (medication_name, " + fields
                + ") = (:name, " + values + ") WHERE id = :id AND user_id = :owner";
    }

    public List<MedicationSchedule> findByUser(User user) {
        return query(user, select + " ORDER BY id", user.getId());
    }

    public MedicationSchedule findByIdAndUser(UUID id, User user) {
        return query(user, select + " AND id = ?", user.getId(), id).stream().findFirst().orElse(null);
    }

    private List<MedicationSchedule> query(User owner, String sql, Object... args) {
        return db.query(sql, (rs, row) -> {
            var schedule = new MedicationSchedule();
            schedule.setUser(owner);
            schedule.setId(rs.getObject(1, UUID.class));
            schedule.setMedicationName(rs.getString(2));
            try {
                schedule.setScheduledDays(json.readValue(rs.getString(3), new TypeReference<List<Integer>>() {}));
                schedule.setScheduledTimes(json.readValue(rs.getString(4), new TypeReference<List<LocalTime>>() {}));
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("Invalid stored schedule");
            }
            return schedule;
        }, args);
    }

    public MedicationSchedule save(MedicationSchedule schedule) {
        boolean create = schedule.getId() == null;
        if (create) schedule.setId(UUID.randomUUID());
        try {
            int rows = new NamedParameterJdbcTemplate(db).update(create ? insert : update, Map.of(
                    "name", schedule.getMedicationName(), "days", json.writeValueAsString(schedule.getScheduledDays()),
                    "times", json.writeValueAsString(schedule.getScheduledTimes()),
                    "id", schedule.getId(), "owner", schedule.getUser().getId()));
            if (rows != 1) throw new IllegalArgumentException("Schedule not found");
            return schedule;
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Invalid schedule");
        }
    }

    public void delete(MedicationSchedule schedule) {
        int rows = db.update("DELETE FROM medication_schedule WHERE id = ? AND user_id = ?",
                schedule.getId(), schedule.getUser().getId());
        if (rows != 1) throw new IllegalArgumentException("Schedule not found");
    }
}
