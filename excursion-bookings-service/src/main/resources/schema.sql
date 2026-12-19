CREATE TABLE IF NOT EXISTS excursion_bookings (
  id           SERIAL PRIMARY KEY,
  visitor_id   INTEGER NOT NULL,
  excursion    TEXT NOT NULL,
  guide        TEXT NOT NULL,
  people_count INTEGER NOT NULL DEFAULT 0,
  paid         BOOLEAN NOT NULL DEFAULT FALSE
);
