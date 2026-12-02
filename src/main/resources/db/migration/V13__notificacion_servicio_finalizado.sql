-- COMPRA-CLI-H05 notifies the offerer when the client confirms the service finished.
-- SQLite cannot change a CHECK in place: rebuild the table with the new type and keep its rows.
CREATE TABLE notificacion_nueva (
    id INTEGER PRIMARY KEY,
    usuario_id INTEGER NOT NULL REFERENCES usuario (id),
    solicitud_id INTEGER NOT NULL REFERENCES solicitud_compra (id),
    mensaje TEXT NOT NULL CHECK (length(mensaje) BETWEEN 1 AND 500),
    tipo VARCHAR(30) NOT NULL
        CHECK (tipo IN ('SOLICITUD_RECIBIDA', 'CONTRAPROPUESTA_RECIBIDA', 'ACUERDO_CONFIRMADO',
                        'SOLICITUD_RECHAZADA', 'SERVICIO_FINALIZADO')),
    fecha_creacion TIMESTAMP NOT NULL,
    leida BOOLEAN NOT NULL DEFAULT FALSE,
    descartada BOOLEAN NOT NULL DEFAULT FALSE
);

INSERT INTO notificacion_nueva (id, usuario_id, solicitud_id, mensaje, tipo, fecha_creacion, leida, descartada)
SELECT id, usuario_id, solicitud_id, mensaje, tipo, fecha_creacion, leida, descartada FROM notificacion;

DROP TABLE notificacion;
ALTER TABLE notificacion_nueva RENAME TO notificacion;

CREATE INDEX notificacion_usuario ON notificacion (usuario_id, fecha_creacion);
