package co.edu.uis.simon.repositorio.grupos;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface EstudianteRepository extends JpaRepository<Estudiante, Integer> {

    List<Estudiante> findByGrupoIdOrderByNombreCompletoAsc(Integer grupoId);

    boolean existsByGrupoIdAndCodigoEstudiantil(Integer grupoId, String codigo);

    long countByGrupoId(Integer grupoId);

    java.util.Optional<Estudiante> findByGrupoIdAndCodigoEstudiantil(Integer grupoId, String codigo);

    java.util.Optional<Estudiante> findFirstByCodigoEstudiantilAndGrupoIsNull(String codigo);

    List<Estudiante> findByGrupoIsNullOrderByCodigoEstudiantilAsc();

    /**
     * Crea el estudiante «sin asignar» si aún no existe. Si otra petición lo crea a la vez, esta espera y no
     * hace nada (en vez de fallar por duplicado): después basta con leerlo.
     */
    @org.springframework.data.jpa.repository.Modifying
    @Query(value = """
            insert into estudiante (codigo_estudiantil, nombre_completo) values (:codigo, :nombre)
            on conflict (codigo_estudiantil) where grupo_id is null do nothing
            """, nativeQuery = true)
    int crearSinAsignarSiNoExiste(String codigo, String nombre);

    /** Estudiante con ese código inscrito en un grupo que tiene asignado el videojuego. */
    @Query("""
            select e from Estudiante e
            where e.codigoEstudiantil = :codigo and e.grupo.videojuego.id = :videojuegoId
            order by e.grupo.periodoAcademico desc, e.id desc
            """)
    List<Estudiante> buscarInscritoEnVideojuego(String codigo, Integer videojuegoId);
}
