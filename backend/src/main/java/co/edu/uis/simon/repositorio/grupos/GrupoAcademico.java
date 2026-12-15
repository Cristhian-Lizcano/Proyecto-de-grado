package co.edu.uis.simon.repositorio.grupos;

import co.edu.uis.simon.repositorio.administracion.Usuario;
import co.edu.uis.simon.repositorio.videojuegos.Videojuego;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "grupo_academico")
@Getter
@Setter
@NoArgsConstructor
public class GrupoAcademico {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, length = 150)
    private String nombre;

    @Column(name = "periodo_academico", nullable = false, length = 20)
    private String periodoAcademico;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tutor_id", nullable = false)
    private Usuario tutor;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "videojuego_id", nullable = false)
    private Videojuego videojuego;
}
