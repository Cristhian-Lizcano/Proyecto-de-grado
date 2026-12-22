-- =====================================================================
-- V3: integridad de datos ante peticiones simultáneas y reintentos.
-- =====================================================================

-- Control de concurrencia optimista: dos operaciones que modifican a la vez el mismo videojuego (p. ej. una
-- ingesta que agrega variables al esquema y una edición manual) ya no se pisan en silencio.
ALTER TABLE videojuego ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

-- Un mismo identificador de partida del videojuego no puede quedar registrado dos veces. Antes de crear la
-- restricción se desmarcan los posibles repetidos (se conserva la partida más antigua con su identificador).
UPDATE partida p
SET id_origen = NULL
WHERE p.id_origen IS NOT NULL
  AND EXISTS (SELECT 1
              FROM partida o
              WHERE o.videojuego_id = p.videojuego_id
                AND o.id_origen = p.id_origen
                AND (o.recibida_el, o.id) < (p.recibida_el, p.id));
CREATE UNIQUE INDEX uq_partida_origen ON partida (videojuego_id, id_origen) WHERE id_origen IS NOT NULL;

-- Las lecturas que quedaron abiertas se buscan al arrancar para cerrarlas.
CREATE INDEX ix_sincronizacion_en_curso ON sincronizacion (estado) WHERE estado = 'EN_CURSO';
