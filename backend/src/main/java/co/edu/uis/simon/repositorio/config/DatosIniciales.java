package co.edu.uis.simon.repositorio.config;

import co.edu.uis.simon.repositorio.administracion.RolUsuario;
import co.edu.uis.simon.repositorio.administracion.Usuario;
import co.edu.uis.simon.repositorio.administracion.UsuarioRepository;
import co.edu.uis.simon.repositorio.grupos.Estudiante;
import co.edu.uis.simon.repositorio.grupos.EstudianteRepository;
import co.edu.uis.simon.repositorio.grupos.GrupoAcademico;
import co.edu.uis.simon.repositorio.grupos.GrupoAcademicoRepository;
import co.edu.uis.simon.repositorio.videojuegos.ApiKeys;
import co.edu.uis.simon.repositorio.videojuegos.EsquemaVariables;
import co.edu.uis.simon.repositorio.videojuegos.EsquemaVariables.TipoDato;
import co.edu.uis.simon.repositorio.videojuegos.EsquemaVariables.TipoEvento;
import co.edu.uis.simon.repositorio.videojuegos.EsquemaVariables.Variable;
import co.edu.uis.simon.repositorio.videojuegos.Videojuego;
import co.edu.uis.simon.repositorio.videojuegos.VideojuegoRepository;
import co.edu.uis.simon.repositorio.integracion.CifradoCredenciales;
import co.edu.uis.simon.repositorio.integracion.FuenteApi;
import co.edu.uis.simon.repositorio.integracion.FuenteApiRepository;
import co.edu.uis.simon.repositorio.integracion.MapeoApi;
import co.edu.uis.simon.repositorio.seguridad.VerificacionSecretos;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Crea el administrador inicial si no existe ningún usuario y, si está habilitado, datos de demostración
 * (tutor, videojuego con API key conocida, grupo y estudiantes) para probar la integración con el simulador.
 */
@Component
public class DatosIniciales implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DatosIniciales.class);

    private final UsuarioRepository usuarios;
    private final VideojuegoRepository videojuegos;
    private final GrupoAcademicoRepository grupos;
    private final EstudianteRepository estudiantes;
    private final PasswordEncoder codificador;
    private final FuenteApiRepository fuentes;
    private final CifradoCredenciales cifrado;

    @Value("${app.admin-inicial.correo}") private String adminCorreo;
    @Value("${app.admin-inicial.contrasena}") private String adminContrasena;
    @Value("${app.admin-inicial.nombre}") private String adminNombre;
    @Value("${app.demo.habilitado}") private boolean demoHabilitado;
    @Value("${app.demo.api-key:}") private String demoApiKey;
    @Value("${app.demo.tutor-contrasena:}") private String demoTutorContrasena;
    @Value("${app.demo.url-api-juego:}") private String demoUrlApiJuego;

    static final String NOMBRE_JUEGO_API = "Aventura de fracciones (API de ejemplo)";

    public DatosIniciales(UsuarioRepository usuarios, VideojuegoRepository videojuegos, GrupoAcademicoRepository grupos,
                          EstudianteRepository estudiantes, PasswordEncoder codificador, FuenteApiRepository fuentes,
                          CifradoCredenciales cifrado) {
        this.fuentes = fuentes;
        this.cifrado = cifrado;
        this.usuarios = usuarios;
        this.videojuegos = videojuegos;
        this.grupos = grupos;
        this.estudiantes = estudiantes;
        this.codificador = codificador;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (usuarios.count() == 0) {
            List<String> errores = new java.util.ArrayList<>();
            VerificacionSecretos.revisar(errores, "ADMIN_CONTRASENA", adminContrasena, 8);
            if (!errores.isEmpty()) {
                throw new IllegalStateException("No se puede crear el administrador inicial: " + String.join("; ", errores)
                        + ". Defina ADMIN_CONTRASENA en .env (node preparar-entorno.mjs lo genera)");
            }
            Usuario admin = usuario(adminNombre, adminCorreo, adminContrasena, RolUsuario.ADMIN);
            log.warn("Administrador inicial creado: {} (su contraseña es la de ADMIN_CONTRASENA)", admin.getCorreoElectronico());
            if (demoHabilitado) {
                crearDemo(admin);
            }
        } else {
            avisarCredencialesPublicadas();
        }
        if (demoHabilitado && demoUrlApiJuego != null && !demoUrlApiJuego.isBlank()
                && videojuegos.findAllByOrderByNombreAsc().stream().noneMatch(v -> v.getNombre().equals(NOMBRE_JUEGO_API))) {
            crearDemoApi();
        }
    }

    /**
     * Una base de datos creada con una versión anterior puede conservar las credenciales que venían por defecto
     * y que son públicas. No se cambian solas (son datos del usuario), pero se avisa en cada arranque.
     */
    private void avisarCredencialesPublicadas() {
        String[][] conocidas = {{adminCorreo, "Admin123*"}, {"admin@uis.edu.co", "Admin123*"}, {"tutor@uis.edu.co", "Tutor123*"}};
        java.util.Set<String> avisados = new java.util.HashSet<>();
        for (String[] c : conocidas) {
            usuarios.findByCorreoElectronicoIgnoreCase(c[0])
                    .filter(u -> Boolean.TRUE.equals(u.getActivo()) && codificador.matches(c[1], u.getContrasenaHash()))
                    .filter(u -> avisados.add(u.getCorreoElectronico()))
                    .ifPresent(u -> log.error("SEGURIDAD: la cuenta {} conserva la contraseña de ejemplo publicada en el "
                            + "repositorio. Cámbiela desde «Usuarios» o desactive la cuenta.", u.getCorreoElectronico()));
        }
        videojuegos.findByApiKeyHash(ApiKeys.hash("demo-api-key-solo-para-desarrollo"))
                .ifPresent(v -> log.error("SEGURIDAD: el videojuego «{}» conserva la API key de ejemplo publicada en el "
                        + "repositorio. Regenérela desde «Videojuegos».", v.getNombre()));
    }

    /**
     * Videojuego de ejemplo que expone su propia API con un formato distinto al contrato mínimo
     * (simulador/api-juego.mjs). Muestra el mapeo: el prototipo lee esa API y descubre sus variables solo.
     */
    private void crearDemoApi() {
        Usuario admin = usuarios.findByRolAndActivoTrueOrderByNombreCompletoAsc(RolUsuario.ADMIN).stream().findFirst()
                .orElse(null);
        if (admin == null) return;
        Videojuego v = new Videojuego();
        v.setNombre(NOMBRE_JUEGO_API);
        v.setDescripcion("Juego de fracciones que expone sus partidas en su propia API (formato distinto al contrato "
                + "mínimo). El prototipo la lee con un mapeo y descubre sus variables automáticamente.");
        v.setAreaConocimiento("Matemáticas");
        v.setApiKeyHash(ApiKeys.hash(ApiKeys.generar()));
        v.setCreador(admin);
        v.setEsquemaVariables(EsquemaVariables.vacio());
        videojuegos.save(v);

        FuenteApi f = new FuenteApi();
        f.setVideojuego(v);
        f.setUrl(demoUrlApiJuego.trim());
        f.setTipoAutenticacion(FuenteApi.TipoAutenticacion.CABECERA);
        f.setNombreCabecera("X-Game-Token");
        f.setCredencialCifrada(cifrado.cifrar("token-demo-juego"));
        f.setMapeo(new MapeoApi("data.sessions", "session_id", "player.student_code", "player.name", "start_time",
                "end_time", null, "status", List.of("quit", "timeout"), "stats", "log", "action", "at", "details",
                "since", MapeoApi.TipoPaginacion.PAGINA, "page", null));
        f.setIntervaloMinutos(15);
        f.setActiva(true);
        fuentes.save(f);

        usuarios.findByCorreoElectronicoIgnoreCase("tutor@uis.edu.co").filter(t -> t.getRol() == RolUsuario.TUTOR)
                .ifPresent(tutor -> {
                    GrupoAcademico g = new GrupoAcademico();
                    g.setNombre("Matemáticas básicas A1");
                    g.setPeriodoAcademico("2026-2");
                    g.setTutor(tutor);
                    g.setVideojuego(v);
                    grupos.save(g);
                    String[][] lista = {{"2200001", "Ana María Rojas"}, {"2200002", "Carlos Andrés Pérez"},
                            {"2200003", "Laura Sofía Gómez"}, {"2200004", "Juan David Martínez"}};
                    for (String[] d : lista) {
                        Estudiante e = new Estudiante();
                        e.setGrupo(g);
                        e.setCodigoEstudiantil(d[0]);
                        e.setNombreCompleto(d[1]);
                        estudiantes.save(e);
                    }
                });
        log.warn("Videojuego de ejemplo con API creado: '{}' leyendo {}", NOMBRE_JUEGO_API, demoUrlApiJuego);
    }

    private void crearDemo(Usuario admin) {
        Usuario tutor = usuario("Tutor de demostración", "tutor@uis.edu.co", demoTutorContrasena, RolUsuario.TUTOR);

        Videojuego v = new Videojuego();
        v.setNombre("Videojuego de demostración");
        v.setDescripcion("Juego de preguntas por niveles usado para probar la integración (simulador incluido).");
        v.setAreaConocimiento("Demostración");
        v.setApiKeyHash(ApiKeys.hash(demoApiKey));
        v.setCreador(admin);
        v.setEsquemaVariables(new EsquemaVariables(
                List.of(new Variable("puntaje", TipoDato.NUMERO, "Puntaje final de la partida"),
                        new Variable("nivelMaximo", TipoDato.NUMERO, "Nivel más alto alcanzado"),
                        new Variable("aciertos", TipoDato.NUMERO, "Respuestas correctas"),
                        new Variable("errores", TipoDato.NUMERO, "Respuestas incorrectas"),
                        new Variable("aprobado", TipoDato.BOOLEANO, "Superó el puntaje mínimo")),
                List.of(new TipoEvento("inicio_nivel", "Comienza un nivel",
                                List.of(new Variable("nivel", TipoDato.NUMERO, null))),
                        new TipoEvento("respuesta", "Responde una pregunta",
                                List.of(new Variable("nivel", TipoDato.NUMERO, null),
                                        new Variable("pregunta", TipoDato.TEXTO, "Identificador de la pregunta"),
                                        new Variable("tema", TipoDato.TEXTO, "Tema evaluado"),
                                        new Variable("correcta", TipoDato.BOOLEANO, null),
                                        new Variable("tiempoRespuesta", TipoDato.NUMERO, "Segundos en responder"))),
                        new TipoEvento("fin_nivel", "Termina un nivel",
                                List.of(new Variable("nivel", TipoDato.NUMERO, null),
                                        new Variable("puntaje", TipoDato.NUMERO, null))))));
        videojuegos.save(v);

        GrupoAcademico g = new GrupoAcademico();
        g.setNombre("Grupo de demostración");
        g.setPeriodoAcademico("2026-2");
        g.setTutor(tutor);
        g.setVideojuego(v);
        grupos.save(g);

        String[][] lista = {
                {"2200001", "Ana María Rojas"}, {"2200002", "Carlos Andrés Pérez"}, {"2200003", "Laura Sofía Gómez"},
                {"2200004", "Juan David Martínez"}, {"2200005", "Valentina Torres"}, {"2200006", "Santiago Herrera"}};
        for (String[] d : lista) {
            Estudiante e = new Estudiante();
            e.setGrupo(g);
            e.setCodigoEstudiantil(d[0]);
            e.setNombreCompleto(d[1]);
            estudiantes.save(e);
        }
        log.warn("Datos de demostración creados: tutor@uis.edu.co (contraseña de DEMO_TUTOR_CONTRASENA) y un "
                + "videojuego con la API key de DEMO_API_KEY. No los use con datos reales.");
    }

    private Usuario usuario(String nombre, String correo, String contrasena, RolUsuario rol) {
        Usuario u = new Usuario();
        u.setNombreCompleto(nombre);
        u.setCorreoElectronico(correo.toLowerCase());
        u.setContrasenaHash(codificador.encode(contrasena));
        u.setRol(rol);
        u.setActivo(true);
        return usuarios.save(u);
    }
}
