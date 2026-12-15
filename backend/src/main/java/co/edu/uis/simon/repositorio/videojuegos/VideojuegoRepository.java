package co.edu.uis.simon.repositorio.videojuegos;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface VideojuegoRepository extends JpaRepository<Videojuego, Integer> {

    Optional<Videojuego> findByApiKeyHash(String apiKeyHash);

    List<Videojuego> findAllByOrderByNombreAsc();

    /** Videojuegos asignados a algún grupo del tutor. */
    @Query("select distinct g.videojuego from GrupoAcademico g where g.tutor.id = :tutorId order by g.videojuego.nombre")
    List<Videojuego> findAsignadosATutor(Integer tutorId);

    @Query("select count(g) > 0 from GrupoAcademico g where g.tutor.id = :tutorId and g.videojuego.id = :videojuegoId")
    boolean tutorTieneAcceso(Integer tutorId, Integer videojuegoId);
}
