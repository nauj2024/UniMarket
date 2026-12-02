-- Colección de servicios guardados por cada usuario.
CREATE TABLE servicio_guardado (
    id INTEGER PRIMARY KEY,
    usuario_id INTEGER NOT NULL REFERENCES usuario (id),
    servicio_id INTEGER NOT NULL REFERENCES servicio (id),
    fecha_guardado TIMESTAMP NOT NULL,
    UNIQUE (usuario_id, servicio_id)
);

-- Listar los servicios guardados de un usuario, del más reciente al más antiguo.
CREATE INDEX servicio_guardado_usuario_fecha
    ON servicio_guardado (usuario_id, fecha_guardado DESC, id DESC);
