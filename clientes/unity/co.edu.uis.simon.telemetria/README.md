# Cliente Unity de telemetría (UIS – SIMON)

Paquete de Unity para enviar las partidas de un videojuego serio al prototipo web de seguimiento.

- Arma el JSON de la API con **Newtonsoft.Json**, porque `JsonUtility` no admite los diccionarios libres de
  métricas y eventos.
- **No pierde partidas**: cada partida se guarda en disco antes de enviarse. Si no hay conexión, se reintenta
  cada minuto y en la siguiente ejecución del juego.
- Si el juego se cierra o el sistema lo mata en medio de una partida, esta se envía como `ABANDONADA`.
- Reintentos seguros: cada partida lleva un UUID y el servidor no la duplica.
- Valida las claves (letras, números y `_`) y los tipos (número, booleano o texto) antes de enviar.
- Requiere Unity 2021.3 o superior. Las clases `SesionPartida`, `PartidaDto` y `ColaPartidas` no dependen de
  Unity: un adaptador en .NET puede reutilizarlas.

## Instalación

1. Copie la carpeta `co.edu.uis.simon.telemetria` dentro de la carpeta `Packages/` del proyecto Unity.
   También puede usar *Window → Package Manager → + → Add package from disk…* y elegir su `package.json`.
   Unity instala sola la dependencia `com.unity.nuget.newtonsoft-json`.
2. *Assets → Create → UIS SIMON → Configuración de telemetría*: cree el recurso y escriba la **URL del
   backend** y la **API key** que le entregó el administrador.
3. En la primera escena, cree un GameObject vacío, agréguele el componente **ClienteTelemetria** y asígnele
   la configuración. El objeto persiste entre escenas.

## Uso

```csharp
using Uis.Simon.Telemetria;

// Al empezar (después de que el estudiante escriba su código estudiantil)
var sesion = ClienteTelemetria.Instancia.IniciarPartida("2200001");

// Durante el juego: eventos con objetos anónimos y métricas de resumen
sesion.Evento("respuesta", new { nivel = 1, tema = "celula", correcta = true, tiempoRespuesta = 4.2 });
sesion.SumarMetrica("aciertos");
sesion.Metrica("nivelMaximo", 2);

// Al terminar o al salir al menú
ClienteTelemetria.Instancia.FinalizarPartida(EstadoPartida.Completada); // o EstadoPartida.Abandonada
```

Las claves y tipos de evento deben coincidir con el **esquema de variables** declarado para el videojuego en
el prototipo. Si no coinciden, la partida se guarda igual, pero esas variables no aparecen al configurar
informes.

Eventos para mostrar el estado en la interfaz:

```csharp
ClienteTelemetria.Instancia.PartidaEnviada += id => Debug.Log("Enviada " + id);
ClienteTelemetria.Instancia.PartidaRechazada += (id, motivo) => MostrarAviso(motivo); // p. ej. código no inscrito
ClienteTelemetria.Instancia.ErrorDeConexion += motivo => MostrarIconoSinConexion();
ClienteTelemetria.Instancia.VerificarConexion((ok, msg) => Debug.Log(ok ? "Conectado" : msg));
```

El paquete trae un ejemplo completo (*Package Manager → Samples → Ejemplo básico*).

## Qué pasa con cada respuesta del servidor

| Respuesta | Acción del cliente |
|---|---|
| `201` / `200` | Borra la partida de la cola local. |
| `400` / `422` | La mueve a `persistentDataPath/telemetria/rechazadas/` con el motivo. Ejemplos: estudiante no inscrito, tipo de dato incorrecto. |
| `401` | API key inválida: conserva las partidas y avisa por `ErrorDeConexion`. |
| Sin conexión / `5xx` | Conserva las partidas y reintenta más tarde. |

## Consideraciones

- **Código estudiantil**: el juego debe pedírselo al estudiante (pantalla de ingreso). Debe estar inscrito
  en un grupo que tenga asignado el videojuego.
- **API key**: queda dentro del ejecutable y alguien podría extraerla. No la suba a repositorios públicos. Si
  se filtra, el administrador puede regenerarla. En WebGL también queda visible en el navegador.
- **WebGL**: el servidor ya permite el envío desde otros dominios. Si el juego se publica en HTTPS, el
  backend también debe estar en HTTPS. La cola local usa `persistentDataPath` (IndexedDB). Según la versión
  de Unity, puede requerir sincronización manual del sistema de archivos. Pruébelo en el navegador destino.
- **Tamaño**: máximo 10 000 eventos por partida. Los que sobran se descartan con una advertencia.
