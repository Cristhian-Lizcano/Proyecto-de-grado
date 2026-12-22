package co.edu.uis.simon.repositorio.videojuegos;

import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface VideojuegoRepository extends JpaRepository<Videojuego, Integer> {

    Optional<Videojuego> findByApiKeyHash(String apiKeyHash);

    List<Videojuego> findAllByOrderByNombreAsc();

    /**
     * Lee el videojuego bloqueando su fila hasta el fin de la transacción: quien quiera modificarlo a la vez
     * espera su turno. Se usa para agregar variables al esquema sin que dos ingestas se pisen.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Videojuego v where v.id = :id")
    Optional<Videojuego> bloquear(Integer id);

    /** Videojuegos asignados a algún grupo del tutor. */
    @Query("select distinct g.videojuego from GrupoAcademico g where g.tutor.id = :tutorId order by g.videojuego.nombre")
    List<Videojuego> findAsignadosATutor(Integer tutorId);

    @Query("select count(g) > 0 from GrupoAcademico g where g.tutor.id = :tutorId and g.videojuego.id = :videojuegoId")
    boolean tutorTieneAcceso(Integer tutorId, Integer videojuegoId);
}
