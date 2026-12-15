package co.edu.uis.simon.repositorio.grupos;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GrupoAcademicoRepository extends JpaRepository<GrupoAcademico, Integer> {

    List<GrupoAcademico> findAllByOrderByPeriodoAcademicoDescNombreAsc();

    List<GrupoAcademico> findByTutorIdOrderByPeriodoAcademicoDescNombreAsc(Integer tutorId);

    List<GrupoAcademico> findByVideojuegoId(Integer videojuegoId);
}
