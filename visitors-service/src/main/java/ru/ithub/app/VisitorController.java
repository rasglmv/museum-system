package ru.ithub.app;

import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

@RestController
public class VisitorController {

    private static final Logger log = LoggerFactory.getLogger(VisitorController.class);

    private static final RowMapper<Visitor> ROW = (rs, n) -> new Visitor(
            rs.getLong("id"), rs.getString("full_name"), rs.getString("phone"));

    private final JdbcTemplate db;

    public VisitorController(JdbcTemplate db) {
        this.db = db;
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok", "service", "visitors-service");
    }

    @GetMapping("/visitors")
    public List<Visitor> all() {
        return db.query("SELECT * FROM visitors ORDER BY id", ROW);
    }

    @GetMapping("/visitors/{id}")
    public ResponseEntity<Visitor> one(@PathVariable("id") long id) {
        List<Visitor> found = db.query("SELECT * FROM visitors WHERE id = ?", ROW, id);
        if (found.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(found.get(0));
    }

    @PostMapping("/visitors")
    public ResponseEntity<?> create(@RequestBody VisitorInput in) {
        if (in.fullName() == null || in.fullName().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "fullName обязателен"));
        }
        Long id = db.queryForObject(
                "INSERT INTO visitors (full_name, phone) VALUES (?, ?) RETURNING id",
                Long.class, in.fullName(), in.phone());
        log.info("Сохранено: посетитель, id={}", id);
        return ResponseEntity.status(HttpStatus.CREATED).body(new Visitor(id, in.fullName(), in.phone()));
    }

    @PutMapping("/visitors/{id}")
    public ResponseEntity<?> update(@PathVariable("id") long id, @RequestBody VisitorInput in) {
        int rows = db.update("UPDATE visitors SET full_name = ?, phone = ? WHERE id = ?",
                in.fullName(), in.phone(), id);
        if (rows == 0) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(new Visitor(id, in.fullName(), in.phone()));
    }

    @DeleteMapping("/visitors/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") long id) {
        int rows = db.update("DELETE FROM visitors WHERE id = ?", id);
        if (rows == 0) {
            return ResponseEntity.notFound().build();
        }
        log.info("Удалено: посетитель, id={}", id);
        return ResponseEntity.noContent().build();
    }
}
