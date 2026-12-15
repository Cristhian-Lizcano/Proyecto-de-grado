-- =====================================================================
-- V2: lectura (pull) de las APIs que exponen los videojuegos,
--     estudiantes sin asignar y trazabilidad del origen de cada partida.
-- =====================================================================

-- Un estudiante puede llegar desde la API de un videojuego sin estar inscrito en ningún grupo:
-- se registra "sin asignar" (grupo nulo) hasta que un administrador lo asigne.
ALTER TABLE estudiante ALTER COLUMN grupo_id DROP NOT NULL;
CREATE UNIQUE INDEX uq_estudiante_sin_asignar ON estudiante (codigo_estudiantil) WHERE grupo_id IS NULL;

-- Origen de la partida: enviada por el juego (PUSH) o leída de su API (API).
ALTER TABLE partida ADD COLUMN origen VARCHAR(10) NOT NULL DEFAULT 'PUSH' CHECK (origen IN ('PUSH', 'API'));
-- Identificador de la partida en el sistema del videojuego.
ALTER TABLE partida ADD COLUMN id_origen VARCHAR(200);

-- Configuración de lectura de la API de un videojuego.
CREATE TABLE fuente_api (
    id                        SERIAL PRIMARY KEY,
    videojuego_id             INTEGER      NOT NULL UNIQUE REFERENCES videojuego (id) ON DELETE CASCADE,
    url                       VARCHAR(500) NOT NULL,
    tipo_autenticacion        VARCHAR(20)  NOT NULL DEFAULT 'NINGUNA'
                                  CHECK (tipo_autenticacion IN ('NINGUNA', 'CABECERA', 'BEARER')),
    nombre_cabecera           VARCHAR(100),
    credencial_cifrada        TEXT,
    -- Rutas JSON para leer la respuesta de la API; vacío = contrato mínimo recomendado.
    mapeo                     JSONB        NOT NULL DEFAULT '{}'::jsonb,
    intervalo_minutos         INTEGER      NOT NULL DEFAULT 60 CHECK (intervalo_minutos >= 1),
    activa                    BOOLEAN      NOT NULL DEFAULT TRUE,
    -- Fecha a partir de la cual se piden partidas nuevas (lectura incremental).
    cursor_desde              TIMESTAMPTZ,
    ultima_sincronizacion_el  TIMESTAMPTZ,
    creado_el                 TIMESTAMPTZ  NOT NULL DEFAULT now(),
    actualizado_el            TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Historial de cada lectura de una API (manual o automática).
CREATE TABLE sincronizacion (
    id                        BIGSERIAL PRIMARY KEY,
    fuente_id                 INTEGER      NOT NULL REFERENCES fuente_api (id) ON DELETE CASCADE,
    usuario_id                INTEGER      REFERENCES usuario (id),
    iniciada_el               TIMESTAMPTZ  NOT NULL DEFAULT now(),
    finalizada_el             TIMESTAMPTZ,
    estado                    VARCHAR(20)  NOT NULL
                                  CHECK (estado IN ('EN_CURSO', 'EXITOSA', 'PARCIAL', 'FALLIDA')),
    paginas_leidas            INTEGER      NOT NULL DEFAULT 0,
    partidas_leidas           INTEGER      NOT NULL DEFAULT 0,
    partidas_nuevas           INTEGER      NOT NULL DEFAULT 0,
    partidas_existentes       INTEGER      NOT NULL DEFAULT 0,
    partidas_con_error        INTEGER      NOT NULL DEFAULT 0,
    partidas_sin_asignar      INTEGER      NOT NULL DEFAULT 0,
    variables_nuevas          INTEGER      NOT NULL DEFAULT 0,
    mensaje                   TEXT,
    detalles                  JSONB        NOT NULL DEFAULT '{}'::jsonb
);
CREATE INDEX ix_sincronizacion_fuente ON sincronizacion (fuente_id, iniciada_el DESC);
