CREATE TABLE IF NOT EXISTS seats (
  id text PRIMARY KEY,
  demo boolean NOT NULL DEFAULT false,
  token uuid UNIQUE,
  expires timestamptz,
  booking uuid UNIQUE,
  CHECK ((token IS NULL) = (expires IS NULL)),
  CHECK (booking IS NULL OR token IS NOT NULL)
);
INSERT INTO seats(id)
SELECT chr(65+r) || n::text FROM generate_series(0,3) r CROSS JOIN generate_series(1,8) n
ON CONFLICT DO NOTHING;
