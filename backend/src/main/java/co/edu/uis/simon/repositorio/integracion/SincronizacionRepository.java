package co.edu.uis.simon.repositorio.integracion;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SincronizacionRepository extends JpaRepository<Sincronizacion, Long> {

    List<Sincronizacion> findByFuenteIdOrderByIniciadaElDesc(Integer fuenteId, Pageable pagina);
}
