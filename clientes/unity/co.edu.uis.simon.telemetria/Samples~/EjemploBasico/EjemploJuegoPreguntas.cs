using UnityEngine;
using Uis.Simon.Telemetria;

/// <summary>
/// Ejemplo de uso del cliente de telemetría en un juego de preguntas por niveles. Muestra dónde llamar a cada
/// método; adapte los nombres de métricas y eventos al esquema declarado para su videojuego en el prototipo.
/// </summary>
public class EjemploJuegoPreguntas : MonoBehaviour
{
    float inicioPregunta;
    int nivelActual;

    // 1. Pantalla de ingreso: el estudiante escribe su código estudiantil.
    public void AlIngresarCodigo(string codigoEstudiantil)
    {
        ClienteTelemetria.Instancia.IniciarPartida(codigoEstudiantil);
        IniciarNivel(1);
    }

    void IniciarNivel(int nivel)
    {
        nivelActual = nivel;
        ClienteTelemetria.Instancia.SesionActual
            .Evento("inicio_nivel", new { nivel })
            .Metrica("nivelMaximo", nivel);
    }

    public void AlMostrarPregunta() => inicioPregunta = Time.realtimeSinceStartup;

    // 2. Cada respuesta del estudiante genera un evento y actualiza las métricas de resumen.
    public void AlResponder(string idPregunta, string tema, bool correcta)
    {
        var sesion = ClienteTelemetria.Instancia.SesionActual;
        float tiempo = Time.realtimeSinceStartup - inicioPregunta;
        sesion.Evento("respuesta", new
        {
            nivel = nivelActual,
            pregunta = idPregunta,
            tema,
            correcta,
            tiempoRespuesta = System.Math.Round(tiempo, 1)
        });
        sesion.SumarMetrica(correcta ? "aciertos" : "errores");
        if (correcta) sesion.SumarMetrica("puntaje", 100 * nivelActual);
    }

    public void AlTerminarNivel(int puntajeNivel)
    {
        ClienteTelemetria.Instancia.SesionActual.Evento("fin_nivel", new { nivel = nivelActual, puntaje = puntajeNivel });
        if (nivelActual < 3) IniciarNivel(nivelActual + 1);
        else AlTerminarJuego();
    }

    // 3. Al terminar (o si el estudiante sale al menú), se cierra la partida y se envía.
    void AlTerminarJuego()
    {
        var sesion = ClienteTelemetria.Instancia.SesionActual;
        sesion.Metrica("aprobado", sesion.LeerMetrica("puntaje", 0) >= 1800);
        ClienteTelemetria.Instancia.FinalizarPartida(EstadoPartida.Completada);
    }

    public void AlSalirAlMenu() => ClienteTelemetria.Instancia.FinalizarPartida(EstadoPartida.Abandonada);
}
