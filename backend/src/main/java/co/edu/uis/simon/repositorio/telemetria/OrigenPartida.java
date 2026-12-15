package co.edu.uis.simon.repositorio.telemetria;

public enum OrigenPartida {
    /** El videojuego (o un adaptador) envió la partida a la API de recepción. */
    PUSH,
    /** El prototipo leyó la partida de la API que expone el videojuego. */
    API
}
