package co.edu.uis.simon.repositorio.informes;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlantillaInformeRepository extends JpaRepository<PlantillaInforme, Integer> {

    List<PlantillaInforme> findAllByOrderByActualizadoElDesc();

    List<PlantillaInforme> findByTutorIdOrderByActualizadoElDesc(Integer tutorId);
}
