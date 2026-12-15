package co.edu.uis.simon.repositorio.administracion;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UsuarioRepository extends JpaRepository<Usuario, Integer> {

    Optional<Usuario> findByCorreoElectronicoIgnoreCase(String correo);

    boolean existsByCorreoElectronicoIgnoreCase(String correo);

    long countByRolAndActivoTrue(RolUsuario rol);

    List<Usuario> findAllByOrderByNombreCompletoAsc();

    List<Usuario> findByRolAndActivoTrueOrderByNombreCompletoAsc(RolUsuario rol);
}
