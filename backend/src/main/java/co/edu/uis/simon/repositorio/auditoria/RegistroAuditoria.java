package co.edu.uis.simon.repositorio.auditoria;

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

@Entity
@Table(name = "registro_auditoria")
@Getter
@Setter
@NoArgsConstructor
public class RegistroAuditoria {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Usuario que genera la acción. Puede ser nulo en intentos de inicio de sesión con correo inexistente. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    @Column(nullable = false, length = 60)
    private String accion;

    @Column(name = "entidad_afectada", nullable = false, length = 60)
    private String entidadAfectada;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> detalles = new HashMap<>();

    @Column(name = "registrado_el", nullable = false)
    private OffsetDateTime registradoEl;
}
