# VITAIROS-M

Aplicación Android de orientación y bienestar emocional, desarrollada en **Kotlin + Jetpack Compose** para la asignatura **DSY1105 · Desarrollo de Aplicaciones Móviles** (Evaluación Parcial 4).

> **Alcance.** Prototipo académico con **datos 100 % ficticios**. No diagnostica ni reemplaza atención profesional. Los números de ayuda y los enlaces deben verificarse antes de cualquier uso fuera del contexto académico.

## 1. Nombre del proyecto

**VITAIROS-M** · Salud mental digital.

## 2. Integrantes

| Integrante |
|---|---|
| _Felipe Vargas_ |
| _Joaquin Ferrada_ | 

Equipo N.º: 11_

## 3. Funcionalidades

| Pantalla | Qué hace |
|---|---|
| Bienvenida | Aviso inicial y aceptación de condiciones. |
| Inicio | Próximo paso, **clima y mensaje de bienestar (Open-Meteo)**, **frase del día (ZenQuotes)**, acciones frecuentes y estado de sincronización. |
| Registro emocional | Crear un registro de ánimo en 3 pasos (con validación). |
| Historial | Resumen de 7 días y lista de registros: **editar** y **eliminar** (CRUD completo). |
| Orientación | Chat guiado por reglas (simulación de IA) con atajos y detector de frases de riesgo. |
| Agenda | Solicitar, confirmar (demo), cancelar y **eliminar** citas; los profesionales y horarios vienen del servidor. |
| Recursos | Contenido local y enlaces públicos. |
| Ajustes | Recordatorios, estado del servidor, sincronización manual y restablecimiento de datos de prueba. |

 La app siempre trabaja con una copia local (SharedPreferences + JSON). Los cambios se envían en orden a los microservicios y, si no hay conexión, quedan pendientes y se reenvían después. La app lo indica en pantalla («Servidor no disponible · usando datos locales»). Las tarjetas de clima y frase muestran un mensaje y un botón «Reintentar» si no hay red.

**Seguridad.** Detector de frases de riesgo (palabras completas y variantes, sin distinguir tildes) que muestra ayuda inmediata (131, \*4141) y aviso permanente de que la app no es un diagnóstico.

## 4. Endpoints utilizados

### 4.1 API externa 1 · Open-Meteo (clima)

- `GET https://api.open-meteo.com/v1/forecast?latitude=-33.0472&longitude=-71.6127&current=temperature_2m,weather_code&timezone=auto`
- Sin API key. Datos bajo licencia CC BY 4.0: la app muestra el enlace «Weather data by Open-Meteo.com».
- Se consume con Retrofit (`OpenMeteoApi`) y se muestra en la tarjeta **Clima y bienestar** de Inicio. El mensaje de bienestar se calcula en `dominio/Bienestar.kt`.

### 4.2 API externa 2 · ZenQuotes (frase del día)

- `GET https://zenquotes.io/api/today`
- Capa gratuita sin API key (con límite de peticiones). La respuesta se guarda en caché local por día y la app muestra la atribución «Inspirational quotes provided by ZenQuotes API». Las frases vienen en inglés.

### 4.3 Microservicios propios (Spring Boot)

El backend está en la carpeta `vitairos-microservicios/` (dos servicios con H2 en archivo). La app los consume con Retrofit (`RegistrosApi` y `AgendaApi`).

| Servicio | Puerto | Endpoints que usa la app |
|---|---|---|
| `registros-service` | 8081 | `GET /api/registros` · `POST /api/registros` · `PUT /api/registros/{id}` · `DELETE /api/registros/{id}` |
| `agenda-service` | 8082 | `GET /api/profesionales` · `GET /api/citas` · `PATCH /api/citas/{id}/estado` · `DELETE /api/citas/{id}` |

Cuerpos JSON (los ids los asigna el servidor):

```

**Cómo se comunican (offline-first).**

- La app siempre trabaja con una copia local, así que funciona aunque no haya servidor.
- Cada cambio (crear/editar/eliminar un registro, solicitar/confirmar/cancelar/eliminar una cita) se guarda en una **lista de operaciones pendientes** dentro del teléfono y se envía al servidor **en orden**.
- Si no hay conexión, las operaciones **quedan guardadas** (incluso si se cierra la app) y se envían al volver: al abrir la app, al tocar «Sincronizar ahora» en Ajustes o el aviso de estado en Inicio, o al hacer el siguiente cambio.
- Después de enviar, la app **descarga el estado del servidor**, que es la fuente de la verdad (ids, profesionales y citas).
- Un registro creado sin conexión usa un id temporal (`loc-xxxx`) hasta que el servidor responde con su id definitivo.
- Si el servidor rechaza una operación (por ejemplo 409 porque el horario ya fue tomado, o 404), la app la descarta y se actualiza con lo que dice el servidor.
- Los datos de prueba de la app usan los mismos ids que la carga inicial de los servicios (1, 2, 3…), por lo que ambos lados parten alineados.

## 5. Pasos para ejecutar

### 1) Microservicios (primero)

Requisitos: JDK 17+ y Maven 3.9+. Desde la carpeta `vitairos-microservicios/`:

```bash
cd registros-service && mvn spring-boot:run     # terminal 1 -> http://localhost:8081
cd agenda-service && mvn spring-boot:run        # terminal 2 -> http://localhost:8082
```

(En Windows puedes usar `iniciar-servicios.bat`, que abre ambos en ventanas separadas.) La primera vez cargan datos ficticios. Prueba rápida en el navegador: `http://localhost:8081/api/registros` y `http://localhost:8082/api/citas`.

### 2) App móvil

1. Abre la carpeta `VITAIROS-M` con **Android Studio** compatible con AGP 9.x y espera el **Gradle Sync** (requiere internet).
2. Crea un emulador con **API 26 o superior** y pulsa **Run ▶** en el módulo `app`.
3. **Emulador:** no hay que configurar nada, la app usa `http://10.0.2.2:8081/` y `http://10.0.2.2:8082/` (el PC visto desde el emulador).
4. **Teléfono físico** (PC y teléfono en la misma red Wi-Fi): compila con la IP del PC, por ejemplo `./gradlew assembleDebug -PservidorHost=192.168.1.50`, y permite los puertos 8081 y 8082 en el firewall.
5. **Solo datos locales:** `./gradlew assembleDebug -PservidorHost=` (vacío).

En Ajustes › «Servidor (microservicios)» se ve el estado, las URL usadas y los cambios pendientes. Si la app ya estaba instalada con una versión anterior, usa Ajustes › «Restablecer datos de prueba» o desinstálala.

### Pruebas unitarias y cobertura

```bash
./gradlew test                      # ejecuta las pruebas unitarias
./gradlew reporteCoberturaLogica    # genera el reporte JaCoCo de la lógica
```

Reporte HTML: `app/build/reports/jacoco/reporteCoberturaLogica/html/index.html`.

La cobertura se mide sobre la **capa de lógica**: `dominio/`, repositorios y fuentes de datos (`datos/`), mapeos y `ModeloVistaApp` (ViewModel). No incluye las pantallas Compose ni las clases de datos puras (DTO/modelos). Herramientas: JUnit 4, MockK y kotlinx-coroutines-test.

Suites: `DetectorSeguridadTest`, `MotorOrientacionTest`, `BienestarTest`, `SincronizacionYUtilidadesTest`, `RepositorioLocalTest`, `MicroserviciosPruebas`, `ClimaRepositorioTest`, `FraseRepositorioTest`, `ModeloVistaAppTest`. Las de sincronización usan `ServidorFalso`, un servidor en memoria que imita a los microservicios (ids, transiciones de estado, 404 y 409, caídas).

### APK firmado

La firma está configurada en `app/build.gradle.kts` (`signingConfigs.release`) y lee `keystore.properties`, que apunta a `keystore/vitairos-release.jks` (alias `vitairos`).

```bash
./gradlew assembleRelease
```

El APK queda en `app/build/outputs/apk/release/app-release.apk`. Verificar la firma:

```bash
apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
```
## Arquitectura (MVVM por capas)

- **Interfaz:** Compose + Navigation (8 pantallas, transiciones con fundido y tema propio).
- **Estado:** `ModeloVistaApp` (ViewModel) con `StateFlow`; recibe todas sus dependencias por constructor (`FabricaModeloVista` las arma), por lo que es probable con pruebas unitarias.
- **Dominio:** Kotlin puro (`DetectorSeguridad`, `MotorOrientacion`, `Bienestar`, `Sincronizacion`, `Rutas`).
- **Datos:** `RepositorioLocal` (sobre la abstracción `Almacen`, guarda también las operaciones pendientes), `FuenteMicroservicios` (Retrofit hacia registros-service y agenda-service), `FuenteClima` (Open-Meteo) y `FuenteFrases` (ZenQuotes con caché).

```
app/src/main/java/<paquete>/
├─ MainActivity.kt
├─ datos/            Modelos · Almacen · Repositorio · Fuentes · UrlBase
│  └─ red/           Dtos · ServiciosApi · Red (Retrofit) · Mapeos
├─ dominio/          Rutas · DetectorSeguridad · MotorOrientacion · Bienestar · Sincronizacion
├─ notificaciones/   Recordatorios
└─ ui/               Navegacion · ModeloVistaApp · FabricaModeloVista · Componentes
   ├─ pantallas/     Bienvenida · Inicio · Registro · Orientacion · Agenda · Historial · Recursos · Ajustes
   └─ tema/          Tema
app/src/test/java/<paquete>/   pruebas unitarias
keystore/ · keystore.properties   firma del APK
```

## Pruebas manuales sugeridas

1. **Primer uso:** aceptar el aviso, guardar un registro y verlo en Historial.
2. **CRUD de registros:** Historial › Editar (cambiar ánimo/nota) y Eliminar.
3. **Clima y frase:** abrir Inicio con internet y comprobar ambas tarjetas; con modo avión, comprobar el mensaje y «Reintentar».
4. **Orientación:** tocar «Dormí mal» y usar el atajo «Hacer un registro».
5. **Seguridad:** escribir una frase de riesgo de prueba o registrar ánimo «Muy bajo»; debe aparecer la ayuda inmediata.
6. **Agenda:** solicitar horario, «Demo: confirmar», cancelar y eliminar.
7. **Servidor:** con los microservicios arriba, crear/editar/eliminar registros y solicitar/confirmar/cancelar/eliminar citas, y comprobarlo en `http://localhost:8081/api/registros` y `http://localhost:8082/api/citas`.
8. **Sin conexión:** apagar los servicios, hacer cambios (la app indica «Servidor no disponible» y Ajustes muestra los pendientes), volver a encender y tocar «Sincronizar ahora»: los cambios llegan al servidor.
9. **Persistencia:** cerrar y reabrir la app; los datos se mantienen.
10. **Reinicio:** Ajustes › Restablecer datos de prueba (solo afecta a los datos del teléfono).
