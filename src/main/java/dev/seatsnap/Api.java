package dev.seatsnap;

import java.util.List;
import java.util.UUID;
import java.util.ArrayList;
import java.util.concurrent.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
class Api {
    private final Reservations service;
    private final JdbcTemplate db;
    private final Semaphore lab = new Semaphore(1);
    Api(Reservations service, JdbcTemplate db) { this.service=service; this.db=db; }

    @GetMapping("/seats") List<Reservations.Seat> seats() { return service.seats(); }
    @PostMapping("/seats/{id:[A-D][1-8]}/hold")
    Reservations.Hold hold(@PathVariable String id) { return service.hold(id); }
    @PostMapping("/seats/{id:[A-D][1-8]}/confirm")
    Reservations.Booking confirm(@PathVariable String id,@RequestHeader("X-Hold-Token") UUID token) {
        return service.confirm(id,token);
    }

    record Result(int attempts,int winners,int conflicts,int storedHolds) {}
    @PostMapping("/lab") Result race() throws Exception {
        if (!lab.tryAcquire()) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
        String id = "lab-"+UUID.randomUUID();
        try {
            db.update("INSERT INTO seats(id,demo) VALUES (?,true)", id);
            var start = new CountDownLatch(1);
            try (var pool=Executors.newVirtualThreadPerTaskExecutor()) {
                var futures=new ArrayList<Future<Boolean>>();
                for (int i=0;i<50;i++) futures.add(pool.submit(() -> {
                    start.await();
                    try { service.hold(id); return true; }
                    catch (ResponseStatusException ex) {
                        if (ex.getStatusCode().value()!=409) throw ex;
                        return false;
                    }
                }));
                start.countDown();
                int wins=0;
                for (var future:futures) if (future.get()) wins++;
                int stored=db.queryForObject("SELECT count(*) FROM seats WHERE id=? AND token IS NOT NULL",Integer.class,id);
                return new Result(futures.size(),wins,futures.size()-wins,stored);
            }
        } finally {
            try { db.update("DELETE FROM seats WHERE id=? AND demo",id); }
            finally { lab.release(); }
        }
    }
}
