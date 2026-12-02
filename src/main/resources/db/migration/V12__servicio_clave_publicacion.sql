-- One key per opened publish form. Replaying the same submission finds the service it already
-- created instead of publishing a copy. NULL keys (rows from before this column) never collide.
ALTER TABLE servicio ADD COLUMN clave_publicacion VARCHAR(36)
    CHECK (clave_publicacion IS NULL OR length(clave_publicacion) = 36);

CREATE UNIQUE INDEX servicio_clave_publicacion ON servicio (ofertador_id, clave_publicacion);
