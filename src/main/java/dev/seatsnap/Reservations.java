package dev.seatsnap;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class Reservations {
    record Seat(String id, String status) {}
    record Hold(String seat, UUID token, OffsetDateTime expires) {}
    record Booking(String seat, UUID reference) {}
    private final JdbcTemplate db;

    Reservations(JdbcTemplate db) { this.db = db; }

    List<Seat> seats() {
        return db.query("""
            SELECT id, CASE WHEN booking IS NOT NULL THEN 'booked'
                WHEN expires > clock_timestamp() THEN 'held' ELSE 'available' END AS status
            FROM seats WHERE NOT demo ORDER BY id
            """, (rs,i) -> new Seat(rs.getString("id"), rs.getString("status")));
    }

    private void lock(String id) {
        if (db.queryForList("SELECT id FROM seats WHERE id=? FOR UPDATE", String.class, id).isEmpty())
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    @Transactional
    public Hold hold(String id) {
        lock(id);
        UUID token = UUID.randomUUID();
        var rows = db.query("""
            UPDATE seats SET token=?, expires=clock_timestamp()+interval '5 minutes'
            WHERE id=? AND booking IS NULL AND (token IS NULL OR expires<=clock_timestamp())
            RETURNING expires
            """, (rs,i) -> new Hold(id, token, rs.getObject(1, OffsetDateTime.class)), token,id);
        return rows.stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT));
    }

    @Transactional
    public Booking confirm(String id, UUID token) {
        lock(id);
        var rows = db.query("""
            UPDATE seats SET booking=coalesce(booking,?) WHERE id=? AND token=?
            AND (booking IS NOT NULL OR expires>clock_timestamp()) RETURNING booking
            """, (rs,i) -> new Booking(id, rs.getObject(1, UUID.class)), UUID.randomUUID(),id,token);
        return rows.stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT));
    }
}
