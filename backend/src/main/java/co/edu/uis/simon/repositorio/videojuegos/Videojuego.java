package co.edu.uis.simon.repositorio.videojuegos;

import co.edu.uis.simon.repositorio.administracion.Usuario;
import jakarta.persistence.*;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "videojuego")
@Getter
@Setter
@NoArgsConstructor
public class Videojuego {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, length = 150)
    private String nombre;

    private String descripcion;

    @Column(name = "area_conocimiento", length = 100)
    private String areaConocimiento;

    /** Hash SHA-256 de la API key. La clave en claro solo se muestra al crearla o regenerarla. */
    @Column(name = "api_key_hash", nullable = false, unique = true, length = 64)
    private String apiKeyHash;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "esquema_variables", nullable = false, columnDefinition = "jsonb")
    private EsquemaVariables esquemaVariables = EsquemaVariables.vacio();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "creador_id", nullable = false)
    private Usuario creador;

    @Column(name = "creado_el", nullable = false, updatable = false)
    private OffsetDateTime creadoEl;

    /**
     * Control de concurrencia optimista: si dos operaciones modifican el videojuego a la vez, la segunda falla en
     * vez de sobrescribir a la primera (así no se pierden variables del esquema ni una API key recién generada).
     */
    @Version
    @Column(nullable = false)
    private long version;

    @PrePersist
    void alCrear() {
        if (creadoEl == null) {
            creadoEl = OffsetDateTime.now();
        }
    }
}
