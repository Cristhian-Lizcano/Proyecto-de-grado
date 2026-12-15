package co.edu.uis.simon.repositorio;

import co.edu.uis.simon.repositorio.seguridad.VerificacionSecretos;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.event.ApplicationPreparedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class BackendApplication {

	public static void main(String[] args) {
		SpringApplication aplicacion = new SpringApplication(BackendApplication.class);
		// Antes de crear ningún componente (ni conectarse a la base de datos) se comprueba que los secretos
		// estén definidos y no sean los valores de ejemplo publicados.
		aplicacion.addListeners((ApplicationListener<ApplicationPreparedEvent>) evento ->
				VerificacionSecretos.verificar(evento.getApplicationContext().getEnvironment()));
		aplicacion.run(args);
	}

}
