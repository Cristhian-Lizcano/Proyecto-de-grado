package co.edu.uis.simon.repositorio.telemetria;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface PartidaRepository extends JpaRepository<Partida, UUID>, JpaSpecificationExecutor<Partida> {

    @Query("select count(e) from EventoTelemetria e where e.partida.id = :partidaId")
    long contarEventos(UUID partidaId);

    /** Traslada las partidas de un estudiante a otro (al unir un estudiante "sin asignar" con uno inscrito). */
    @org.springframework.data.jpa.repository.Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Partida p set p.estudiante.id = :destinoId where p.estudiante.id = :origenId")
    int trasladar(Integer origenId, Integer destinoId);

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
