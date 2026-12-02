-- Optimistic locking for service edits: each committed edit increments it.
ALTER TABLE servicio ADD COLUMN version INTEGER NOT NULL DEFAULT 0;
