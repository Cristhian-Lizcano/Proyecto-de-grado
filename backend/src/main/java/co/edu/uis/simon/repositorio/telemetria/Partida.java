package co.edu.uis.simon.repositorio.telemetria;

import co.edu.uis.simon.repositorio.grupos.Estudiante;
import co.edu.uis.simon.repositorio.videojuegos.Videojuego;
import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.Persistable;

@Entity
@Table(name = "partida")
@Getter
@Setter
@NoArgsConstructor
public class Partida implements Persistable<UUID> {

    /** Identificador asignado por el videojuego (o por el servidor si no lo envía); permite reintentos idempotentes. */
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "estudiante_id", nullable = false)
    private Estudiante estudiante;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "videojuego_id", nullable = false)
    private Videojuego videojuego;

    @Column(name = "iniciada_el", nullable = false)
    private OffsetDateTime iniciadaEl;

    @Column(name = "finalizada_el")
    private OffsetDateTime finalizadaEl;

    @Column(name = "duracion_segundos")
    private Integer duracionSegundos;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoPartida estado;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "metricas_resumen", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> metricasResumen = new HashMap<>();

    @Column(name = "recibida_el", nullable = false)
    private OffsetDateTime recibidaEl;

    /** Cómo llegó la partida: enviada por el juego (PUSH) o leída de su API (API). */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private OrigenPartida origen = OrigenPartida.PUSH;

    /** Identificador de la partida en el sistema del videojuego. */
    @Column(name = "id_origen", length = 200)
    private String idOrigen;

    /** Composición: los eventos solo existen dentro de su partida. */
    @OneToMany(mappedBy = "partida", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("ocurridoEl ASC, id ASC")
    private List<EventoTelemetria> eventos = new ArrayList<>();

    /**
     * Como el identificador lo asigna el videojuego, hay que decir explícitamente cuándo la partida es nueva. Así
     * se guarda con un INSERT: si otra petición ya la registró, falla por duplicado (y se trata como reintento)
     * en lugar de sobrescribir la existente.
     */
    @Transient
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private boolean nueva;

    public void marcarNueva() {
        nueva = true;
    }

    @Override
    public boolean isNew() {
        return nueva;
    }

    @PostPersist
    @PostLoad
    void yaGuardada() {
        nueva = false;
    }

    public void agregarEvento(EventoTelemetria evento) {
        evento.setPartida(this);
        eventos.add(evento);
    }
}
