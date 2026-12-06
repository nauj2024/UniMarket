-- Reseña de una experiencia cerrada: una por autor y solicitud.
CREATE TABLE resena (
    id INTEGER PRIMARY KEY,
    solicitud_id INTEGER NOT NULL REFERENCES solicitud_compra (id),
    autor_id INTEGER NOT NULL REFERENCES usuario (id),
    resenado_id INTEGER NOT NULL REFERENCES usuario (id),
    calificacion INTEGER NOT NULL CHECK (calificacion BETWEEN 1 AND 5),
    comentario VARCHAR(1000),
    fecha_publicacion TIMESTAMP NOT NULL,
    fecha_actualizacion TIMESTAMP NOT NULL,
    -- Cuándo el reseñado la vio en su inicio; NULL mientras sea nueva para él.
    fecha_vista TIMESTAMP,
    UNIQUE (solicitud_id, autor_id),
    CHECK (autor_id <> resenado_id)
);

-- Listar las reseñas recibidas por un perfil y calcular su promedio.
CREATE INDEX resena_resenado ON resena (resenado_id, fecha_publicacion DESC);