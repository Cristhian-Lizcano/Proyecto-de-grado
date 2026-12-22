package co.edu.uis.simon.repositorio.integracion;

import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface SincronizacionRepository extends JpaRepository<Sincronizacion, Long> {

    List<Sincronizacion> findByFuenteIdOrderByIniciadaElDesc(Integer fuenteId, Pageable pagina);

    /** Cierra como fallidas las lecturas que quedaron abiertas. Devuelve cuántas eran. */
    @Modifying
    @Query("""
            update Sincronizacion s set s.estado = co.edu.uis.simon.repositorio.integracion.Sincronizacion.Estado.FALLIDA,
                   s.finalizadaEl = :ahora, s.mensaje = :mensaje
            where s.estado = co.edu.uis.simon.repositorio.integracion.Sincronizacion.Estado.EN_CURSO
            """)
    int cerrarEnCurso(OffsetDateTime ahora, String mensaje);
}
