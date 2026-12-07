/* DENUNCIA-USR-H03: sanciones que la plataforma aplica al acumular denuncias válidas. */
CREATE TABLE sancion (
    id INTEGER PRIMARY KEY,
    usuario_id INTEGER NOT NULL REFERENCES usuario (id),
    tipo VARCHAR(30) NOT NULL CHECK (tipo IN ('SUSPENSION_PUBLICACIONES')),
    fecha_aplicacion TIMESTAMP NOT NULL,
    fecha_fin TIMESTAMP NOT NULL,
    denuncias_contadas INTEGER NOT NULL CHECK (denuncias_contadas > 0),
    CHECK (fecha_fin > fecha_aplicacion)
);

CREATE INDEX sancion_usuario ON sancion (usuario_id, fecha_aplicacion);

/* SQLite no permite cambiar un CHECK en el lugar: se reconstruye notificacion con el tipo nuevo, como en V13. */
CREATE TABLE notificacion_nueva (
    id INTEGER PRIMARY KEY,
    usuario_id INTEGER NOT NULL REFERENCES usuario (id),
    solicitud_id INTEGER NOT NULL REFERENCES solicitud_compra (id),
    mensaje TEXT NOT NULL CHECK (length(mensaje) BETWEEN 1 AND 500),
    tipo VARCHAR(30) NOT NULL
        CHECK (tipo IN ('SOLICITUD_RECIBIDA', 'CONTRAPROPUESTA_RECIBIDA', 'ACUERDO_CONFIRMADO',
                        'SOLICITUD_RECHAZADA', 'SERVICIO_FINALIZADO', 'SANCION_APLICADA')),
    fecha_creacion TIMESTAMP NOT NULL,
    leida BOOLEAN NOT NULL DEFAULT FALSE,
    descartada BOOLEAN NOT NULL DEFAULT FALSE
);

INSERT INTO notificacion_nueva (id, usuario_id, solicitud_id, mensaje, tipo, fecha_creacion, leida, descartada)
SELECT id, usuario_id, solicitud_id, mensaje, tipo, fecha_creacion, leida, descartada FROM notificacion;

DROP TABLE notificacion;
ALTER TABLE notificacion_nueva RENAME TO notificacion;

CREATE INDEX notificacion_usuario ON notificacion (usuario_id, fecha_creacion);