package ru.ithub.app;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@RestController
public class ExcursionBookingController {

    private static final Logger log = LoggerFactory.getLogger(ExcursionBookingController.class);

    private static final String CACHE_KEY = "excursion-bookings:all";

    private static final RowMapper<ExcursionBooking> ROW = (rs, n) -> new ExcursionBooking(
            rs.getLong("id"), rs.getLong("visitor_id"), rs.getString("excursion"),
            rs.getString("guide"), rs.getInt("people_count"), rs.getBoolean("paid"));

    private final JdbcTemplate db;
    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final RestClient people;
    private final RestClient notify;
    private final String peopleUrl;
    private final String notifyUrl;

    public ExcursionBookingController(JdbcTemplate db, StringRedisTemplate redis, ObjectMapper json,
                                      @Value("${people.url}") String peopleUrl,
                                      @Value("${notify.url}") String notifyUrl) {
        this.db = db;
        this.redis = redis;
        this.json = json;
        this.peopleUrl = peopleUrl;
        this.notifyUrl = notifyUrl;
        this.people = RestClient.create();
        this.notify = RestClient.create();
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok", "service", "excursion-bookings-service");
    }

    @GetMapping("/excursion-bookings")
    public ResponseEntity<?> all() throws Exception {
        String cached = redis.opsForValue().get(CACHE_KEY);
        if (cached != null) {
            List<ExcursionBooking> list = json.readValue(cached, new TypeReference<List<ExcursionBooking>>() {});
            return ResponseEntity.ok().header("X-Cache", "HIT").body(list);
        }
        List<ExcursionBooking> list = db.query("SELECT * FROM excursion_bookings ORDER BY id", ROW);
        redis.opsForValue().set(CACHE_KEY, json.writeValueAsString(list), 30, TimeUnit.SECONDS);
        return ResponseEntity.ok().header("X-Cache", "MISS").body(list);
    }

    @GetMapping("/excursion-bookings/{id}")
    public ResponseEntity<ExcursionBooking> one(@PathVariable("id") long id) {
        List<ExcursionBooking> found = db.query("SELECT * FROM excursion_bookings WHERE id = ?", ROW, id);
        if (found.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(found.get(0));
    }

    @PostMapping("/excursion-bookings")
    public ResponseEntity<?> create(@RequestBody ExcursionBookingInput in) {
        if (in.visitorId() <= 0) {
            return ResponseEntity.badRequest().body(Map.of("error", "visitorId обязателен"));
        }
        if (in.excursion() == null || in.excursion().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "excursion обязателен"));
        }
        if (in.guide() == null || in.guide().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "guide обязателен"));
        }
        if (in.peopleCount() <= 0) {
            return ResponseEntity.badRequest().body(Map.of("error", "peopleCount должен быть > 0"));
        }
        try {
            people.get().uri(peopleUrl + "/visitors/" + in.visitorId()).retrieve().toBodilessEntity();
        } catch (RestClientException e) {
            log.warn("Посетитель не найден: {}", in.visitorId());
            return ResponseEntity.badRequest().body(Map.of("error", "посетитель не найден: " + in.visitorId()));
        }
        Long id = db.queryForObject(
                "INSERT INTO excursion_bookings (visitor_id, excursion, guide, people_count, paid) " +
                        "VALUES (?, ?, ?, ?, ?) RETURNING id",
                Long.class, in.visitorId(), in.excursion(), in.guide(), in.peopleCount(), in.paid());
        redis.delete(CACHE_KEY);
        sendNotification("Новая запись — бронь экскурсии #" + id + ": " + in.excursion()
                + " (посетитель id=" + in.visitorId() + ")");
        log.info("Сохранено: бронь экскурсии, id={}", id);
        return ResponseEntity.status(HttpStatus.CREATED).body(new ExcursionBooking(
                id, in.visitorId(), in.excursion(), in.guide(), in.peopleCount(), in.paid()));
    }

    @PutMapping("/excursion-bookings/{id}")
    public ResponseEntity<?> update(@PathVariable("id") long id, @RequestBody ExcursionBookingInput in) {
        int rows = db.update("UPDATE excursion_bookings SET visitor_id = ?, excursion = ?, guide = ?, " +
                        "people_count = ?, paid = ? WHERE id = ?",
                in.visitorId(), in.excursion(), in.guide(), in.peopleCount(), in.paid(), id);
        if (rows == 0) {
            return ResponseEntity.notFound().build();
        }
        redis.delete(CACHE_KEY);
        return ResponseEntity.ok(new ExcursionBooking(id, in.visitorId(), in.excursion(),
                in.guide(), in.peopleCount(), in.paid()));
    }

    @DeleteMapping("/excursion-bookings/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") long id) {
        int rows = db.update("DELETE FROM excursion_bookings WHERE id = ?", id);
        if (rows == 0) {
            return ResponseEntity.notFound().build();
        }
        redis.delete(CACHE_KEY);
        log.info("Удалено: бронь экскурсии, id={}", id);
        return ResponseEntity.noContent().build();
    }

    private void sendNotification(String text) {
        try {
            notify.post().uri(notifyUrl + "/notify")
                    .header("Content-Type", "application/json")
                    .body(Map.of("message", text))
                    .retrieve().toBodilessEntity();
        } catch (RestClientException e) {
            log.warn("Не удалось отправить уведомление: {}", e.getMessage());
        }
    }
}
