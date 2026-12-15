package co.edu.uis.simon.repositorio.integracion;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FuenteApiRepository extends JpaRepository<FuenteApi, Integer> {

    Optional<FuenteApi> findByVideojuegoId(Integer videojuegoId);

    List<FuenteApi> findByActivaTrue();
}
