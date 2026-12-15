package co.edu.uis.simon.repositorio.telemetria;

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
@Table(name = "evento_telemetria")
@Getter
@Setter
@NoArgsConstructor
public class EventoTelemetria {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "partida_id", nullable = false)
    private Partida partida;

    @Column(name = "tipo_evento", nullable = false, length = 80)
    private String tipoEvento;

    @Column(name = "ocurrido_el", nullable = false)
    private OffsetDateTime ocurridoEl;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "datos_evento", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> datosEvento = new HashMap<>();
}
