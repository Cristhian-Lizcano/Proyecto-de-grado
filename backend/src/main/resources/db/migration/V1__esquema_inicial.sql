-- =====================================================================
-- Prototipo web de seguimiento de videojuegos serios
-- Esquema inicial: modelo relacional (gestión académica) + JSONB (telemetría)
-- =====================================================================

CREATE TABLE usuario (
    id                  SERIAL PRIMARY KEY,
    nombre_completo     VARCHAR(150) NOT NULL,
    correo_electronico  VARCHAR(150) NOT NULL UNIQUE,
    contrasena_hash     VARCHAR(100) NOT NULL,
    rol                 VARCHAR(20)  NOT NULL CHECK (rol IN ('ADMIN', 'TUTOR')),
    activo              BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_el           TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE registro_auditoria (
    id                  BIGSERIAL PRIMARY KEY,
    usuario_id          INTEGER      REFERENCES usuario (id),
    accion              VARCHAR(60)  NOT NULL,
    entidad_afectada    VARCHAR(60)  NOT NULL,
    detalles            JSONB        NOT NULL DEFAULT '{}'::jsonb,
    registrado_el       TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_auditoria_usuario ON registro_auditoria (usuario_id);
CREATE INDEX ix_auditoria_fecha   ON registro_auditoria (registrado_el DESC);

CREATE TABLE videojuego (
    id                  SERIAL PRIMARY KEY,
    nombre              VARCHAR(150) NOT NULL,
    descripcion         TEXT,
    area_conocimiento   VARCHAR(100),
    api_key_hash        VARCHAR(64)  NOT NULL UNIQUE,
    esquema_variables   JSONB        NOT NULL DEFAULT '{}'::jsonb,
    creador_id          INTEGER      NOT NULL REFERENCES usuario (id),
    creado_el           TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE grupo_academico (
    id                  SERIAL PRIMARY KEY,
    nombre              VARCHAR(150) NOT NULL,
    periodo_academico   VARCHAR(20)  NOT NULL,
    tutor_id            INTEGER      NOT NULL REFERENCES usuario (id),
    videojuego_id       INTEGER      NOT NULL REFERENCES videojuego (id)
);
CREATE INDEX ix_grupo_tutor      ON grupo_academico (tutor_id);
CREATE INDEX ix_grupo_videojuego ON grupo_academico (videojuego_id);

CREATE TABLE estudiante (
    id                  SERIAL PRIMARY KEY,
    codigo_estudiantil  VARCHAR(30)  NOT NULL,
    nombre_completo     VARCHAR(150) NOT NULL,
    grupo_id            INTEGER      NOT NULL REFERENCES grupo_academico (id) ON DELETE CASCADE,
    CONSTRAINT uq_estudiante_grupo UNIQUE (grupo_id, codigo_estudiantil)
);
CREATE INDEX ix_estudiante_codigo ON estudiante (codigo_estudiantil);

CREATE TABLE partida (
    id                  UUID         PRIMARY KEY,
    estudiante_id       INTEGER      NOT NULL REFERENCES estudiante (id),
    videojuego_id       INTEGER      NOT NULL REFERENCES videojuego (id),
    iniciada_el         TIMESTAMPTZ  NOT NULL,
    finalizada_el       TIMESTAMPTZ,
    duracion_segundos   INTEGER,
    estado              VARCHAR(20)  NOT NULL CHECK (estado IN ('COMPLETADA', 'ABANDONADA')),
    metricas_resumen    JSONB        NOT NULL DEFAULT '{}'::jsonb,
    recibida_el         TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_partida_estudiante ON partida (estudiante_id);
CREATE INDEX ix_partida_videojuego ON partida (videojuego_id, iniciada_el);
CREATE INDEX ix_partida_metricas   ON partida USING GIN (metricas_resumen);

CREATE TABLE evento_telemetria (
    id                  BIGSERIAL PRIMARY KEY,
    partida_id          UUID         NOT NULL REFERENCES partida (id) ON DELETE CASCADE,
    tipo_evento         VARCHAR(80)  NOT NULL,
    ocurrido_el         TIMESTAMPTZ  NOT NULL,
    datos_evento        JSONB        NOT NULL DEFAULT '{}'::jsonb
);
CREATE INDEX ix_evento_partida ON evento_telemetria (partida_id, ocurrido_el);
CREATE INDEX ix_evento_tipo    ON evento_telemetria (tipo_evento);
CREATE INDEX ix_evento_datos   ON evento_telemetria USING GIN (datos_evento);

CREATE TABLE plantilla_informe (
    id                  SERIAL PRIMARY KEY,
    titulo              VARCHAR(150) NOT NULL,
    configuracion       JSONB        NOT NULL,
    tutor_id            INTEGER      NOT NULL REFERENCES usuario (id),
    videojuego_id       INTEGER      NOT NULL REFERENCES videojuego (id),
    creado_el           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    actualizado_el      TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_plantilla_tutor ON plantilla_informe (tutor_id);

-- Conversión tolerante de texto JSON a número: devuelve NULL si el valor no es numérico.
-- Necesaria porque cada videojuego envía datos heterogéneos.
CREATE OR REPLACE FUNCTION a_numero(valor TEXT) RETURNS NUMERIC
LANGUAGE plpgsql IMMUTABLE AS $$
BEGIN
    IF valor IS NULL THEN
        RETURN NULL;
    ELSIF valor = 'true' THEN
        RETURN 1;
    ELSIF valor = 'false' THEN
        RETURN 0;
    END IF;
    RETURN valor::NUMERIC;
EXCEPTION WHEN others THEN
    RETURN NULL;
END;
$$;
