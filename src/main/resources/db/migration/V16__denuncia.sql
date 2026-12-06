/* DENUNCIA-USR-H01: denuncia de un incumplimiento sobre una solicitud activa o cerrada. */
CREATE TABLE denuncia (
    id INTEGER PRIMARY KEY,
    solicitud_id INTEGER NOT NULL REFERENCES solicitud_compra (id),
    denunciante_id INTEGER NOT NULL REFERENCES usuario (id),
    denunciado_id INTEGER NOT NULL REFERENCES usuario (id),
    motivo VARCHAR(500) NOT NULL,
    evidencia_texto VARCHAR(2000),
    evidencia_imagen BLOB,
    evidencia_imagen_tipo VARCHAR(50),
    estado VARCHAR(20) NOT NULL CHECK (estado IN ('ACTIVA', 'RESUELTA')),
    fecha_registro TIMESTAMP NOT NULL,
    UNIQUE (solicitud_id, denunciante_id),
    CHECK (denunciante_id <> denunciado_id),
    CHECK (evidencia_texto IS NOT NULL OR evidencia_imagen IS NOT NULL)
);

/*Listar las denuncias de un perfil por estado. */
CREATE INDEX denuncia_denunciado ON denuncia (denunciado_id, estado);