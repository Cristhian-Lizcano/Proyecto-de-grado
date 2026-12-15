package co.edu.uis.simon.repositorio.integracion;

import co.edu.uis.simon.repositorio.administracion.Usuario;
import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Registro de una lectura de la API de un videojuego. */
@Entity
@Table(name = "sincronizacion")
@Getter
@Setter
@NoArgsConstructor
public class Sincronizacion {

    public enum Estado { EN_CURSO, EXITOSA, PARCIAL, FALLIDA }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fuente_id", nullable = false)
    private FuenteApi fuente;

    /** Usuario que la lanzó; nulo si fue automática. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    @Column(name = "iniciada_el", nullable = false)
    private OffsetDateTime iniciadaEl;

    @Column(name = "finalizada_el")
    private OffsetDateTime finalizadaEl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Estado estado;

    @Column(name = "paginas_leidas", nullable = false) private int paginasLeidas;
    @Column(name = "partidas_leidas", nullable = false) private int partidasLeidas;
    @Column(name = "partidas_nuevas", nullable = false) private int partidasNuevas;
    @Column(name = "partidas_existentes", nullable = false) private int partidasExistentes;
    @Column(name = "partidas_con_error", nullable = false) private int partidasConError;
    @Column(name = "partidas_sin_asignar", nullable = false) private int partidasSinAsignar;
    @Column(name = "variables_nuevas", nullable = false) private int variablesNuevas;

    private String mensaje;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> detalles = new HashMap<>();
}
