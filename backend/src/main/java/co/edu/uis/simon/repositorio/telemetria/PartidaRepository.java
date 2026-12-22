package co.edu.uis.simon.repositorio.telemetria;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface PartidaRepository extends JpaRepository<Partida, UUID>, JpaSpecificationExecutor<Partida> {

    java.util.Optional<Partida> findFirstByVideojuegoIdAndIdOrigen(Integer videojuegoId, String idOrigen);

    @Query("select count(e) from EventoTelemetria e where e.partida.id = :partidaId")
    long contarEventos(UUID partidaId);

    /** Traslada a otro estudiante solo las partidas de un videojuego (las de otros videojuegos no se tocan). */
    @org.springframework.data.jpa.repository.Modifying(flushAutomatically = true)
    @Query("""
            update Partida p set p.estudiante.id = :destinoId
            where p.estudiante.id = :origenId and p.videojuego.id = :videojuegoId
            """)
    int trasladarDeVideojuego(Integer origenId, Integer destinoId, Integer videojuegoId);

    @Query("select count(p) from Partida p where p.estudiante.id = :estudianteId")
    long contarDeEstudiante(Integer estudianteId);

    @Query("select count(p) from Partida p where p.estudiante.id = :estudianteId and p.videojuego.id = :videojuegoId")
    long contarDeEstudianteEnVideojuego(Integer estudianteId, Integer videojuegoId);

    /**
     * Igual que {@link #resumenSinAsignar()}, pero contando solo las partidas de los videojuegos indicados: es lo
     * que puede ver un tutor (los videojuegos de sus grupos). Omite a quienes no jugaron ninguno de ellos.
     */
    @Query(value = """
            select e.id, count(p.id), min(p.iniciada_el), max(p.iniciada_el),
                   string_agg(distinct v.nombre, ', '), string_agg(distinct cast(v.id as text), ',')
            from estudiante e
            join partida p on p.estudiante_id = e.id
            join videojuego v on v.id = p.videojuego_id
            where e.grupo_id is null and p.videojuego_id in (:videojuegoIds)
            group by e.id
            """, nativeQuery = true)
    java.util.List<Object[]> resumenSinAsignarDeVideojuegos(java.util.Collection<Integer> videojuegoIds);

    /** Partidas de cada estudiante de un grupo: [estudianteId, cantidad, última]. Omite a quienes no han jugado. */
    @Query(value = """
            select p.estudiante_id, count(p.id), max(p.iniciada_el)
            from partida p
            join estudiante e on e.id = p.estudiante_id
            where e.grupo_id = :grupoId
            group by p.estudiante_id
            """, nativeQuery = true)
    java.util.List<Object[]> resumenDeGrupo(Integer grupoId);

    /** Resumen de partidas de los estudiantes sin grupo: [estudianteId, cantidad, primera, última, videojuegos]. */
    @Query(value = """
            select e.id, count(p.id), min(p.iniciada_el), max(p.iniciada_el),
                   string_agg(distinct v.nombre, ', '), string_agg(distinct cast(v.id as text), ',')
            from estudiante e
            left join partida p on p.estudiante_id = e.id
            left join videojuego v on v.id = p.videojuego_id
            where e.grupo_id is null
            group by e.id
            """, nativeQuery = true)
    java.util.List<Object[]> resumenSinAsignar();
}
