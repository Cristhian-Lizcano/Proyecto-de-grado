package co.edu.uis.simon.repositorio.informes;

import co.edu.uis.simon.repositorio.administracion.Usuario;
import co.edu.uis.simon.repositorio.videojuegos.Videojuego;
import jakarta.persistence.*;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "plantilla_informe")
@Getter
@Setter
@NoArgsConstructor
public class PlantillaInforme {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, length = 150)
    private String titulo;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private ConfiguracionInforme configuracion;

    /** Tutor (o administrador) que configura la plantilla. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tutor_id", nullable = false)
    private Usuario tutor;

    /** Videojuego cuyo esquema de variables define la estructura del informe. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "videojuego_id", nullable = false)
    private Videojuego videojuego;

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
