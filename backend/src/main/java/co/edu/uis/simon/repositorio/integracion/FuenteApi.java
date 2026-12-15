package co.edu.uis.simon.repositorio.integracion;

import co.edu.uis.simon.repositorio.videojuegos.Videojuego;
import jakarta.persistence.*;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** API expuesta por un videojuego, de la que el prototipo lee las partidas. */
@Entity
@Table(name = "fuente_api")
@Getter
@Setter
@NoArgsConstructor
public class FuenteApi {

    public enum TipoAutenticacion { NINGUNA, CABECERA, BEARER }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "videojuego_id", nullable = false, unique = true)
    private Videojuego videojuego;

    @Column(nullable = false, length = 500)
    private String url;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_autenticacion", nullable = false, length = 20)
    private TipoAutenticacion tipoAutenticacion = TipoAutenticacion.NINGUNA;

    @Column(name = "nombre_cabecera", length = 100)
    private String nombreCabecera;

    /** Credencial cifrada con AES-GCM; nunca se devuelve al frontend. */
    @Column(name = "credencial_cifrada")
    private String credencialCifrada;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private MapeoApi mapeo;

    @Column(name = "intervalo_minutos", nullable = false)
    private Integer intervaloMinutos = 60;

    @Column(nullable = false)
    private Boolean activa = true;

    @Column(name = "cursor_desde")
    private OffsetDateTime cursorDesde;

    @Column(name = "ultima_sincronizacion_el")
    private OffsetDateTime ultimaSincronizacionEl;

    @Column(name = "creado_el", nullable = false, updatable = false)
    private OffsetDateTime creadoEl;

    @Column(name = "actualizado_el", nullable = false)
    private OffsetDateTime actualizadoEl;

    @PrePersist
    void alCrear() {
        creadoEl = OffsetDateTime.now();
        actualizadoEl = creadoEl;
    }

    @PreUpdate
    void alActualizar() {
        actualizadoEl = OffsetDateTime.now();
    }
}
