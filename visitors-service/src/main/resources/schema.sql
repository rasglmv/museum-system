CREATE TABLE IF NOT EXISTS visitors (
  id        SERIAL PRIMARY KEY,
  full_name TEXT NOT NULL,
  phone     TEXT NOT NULL
);
