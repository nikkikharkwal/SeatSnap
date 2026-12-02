package dev.seatsnap;

import static org.junit.jupiter.api.Assertions.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@SpringBootTest
class ReservationsTest {
    @Container static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");
    @DynamicPropertySource static void database(DynamicPropertyRegistry props) {
        props.add("spring.datasource.url",postgres::getJdbcUrl);
        props.add("spring.datasource.username",postgres::getUsername);
        props.add("spring.datasource.password",postgres::getPassword);
    }
    @Autowired Reservations service;
    @Autowired JdbcTemplate db;
    @Autowired Api api;

    @Test void fiftyContendersProduceOneStoredHold() throws Exception {
        assertEquals(new Api.Result(50,1,49,1),api.race());
        assertEquals(32,service.seats().size());
    }

    @Test void onlyHolderCanConfirmAndRetriesReturnOriginalBooking() {
        var hold=service.hold("A1");
        conflict(() -> service.confirm("A1",UUID.randomUUID()));
        var first=service.confirm("A1",hold.token());
        db.update("UPDATE seats SET expires=clock_timestamp()-interval '1 second' WHERE id='A1'");
        assertEquals(first, service.confirm("A1",hold.token()));
        conflict(() -> service.hold("A1"));
    }

    @Test void expiredOwnerCannotConfirmEvenAfterReassignment() {
        var old=service.hold("A2");
        db.update("UPDATE seats SET expires=clock_timestamp() WHERE id='A2'");
        conflict(() -> service.confirm("A2",old.token()));
        var fresh=service.hold("A2");
        assertNotEquals(old.token(),fresh.token());
        conflict(() -> service.confirm("A2",old.token()));
        assertNotNull(service.confirm("A2",fresh.token()).reference());
    }
    private static void conflict(Runnable operation) {
        assertEquals(409,assertThrows(ResponseStatusException.class,operation::run).getStatusCode().value());
    }
}
