# Simulador Concurrente · Taller Mecánico Automotriz

Proyecto final de **Programación Concurrente (Corte 03)** desarrollado en **Java 25** y **FXGL 25.0.1** bajo arquitectura estricta **MVVM + Patrón Observer**.

Simula en tiempo real un taller mecánico automotriz donde múltiples **Vehículos**, **Mecánicos** y **Almacenistas** se ejecutan cada uno en su propio **hilo virtual** (`Thread.ofVirtual()`) y compiten de manera coordinada por bahías hidráulicas limitadas (**`Semaphore`**), atención técnica (**Monitor Barbero Dormilón**) y un mostrador de refacciones de capacidad acotada (**Monitor Productor-Consumidor** con `ReentrantLock` y `Condition`).

---

## Arquitectura MVVM y separación de capas

```text
src/main/java/taller/
├── app/          Arranque de la aplicación (Launcher, TallerApp extends GameApplication)
├── model/        Lógica pura de concurrencia, actores, Semaphore, monitores y Observer (0 imports UI)
├── viewmodel/    SimuladorViewModel: propiedades observables JavaFX, validación y comandos (0 imports FXGL/Scene)
└── view/         Escena interactiva FXGL, interpolación de entidades, paneles y modales
```

- **`taller.model`** no importa ninguna clase de JavaFX ni de FXGL; notifica cambios mediante la interfaz propia `SimulacionListener` y puede ejecutarse y probarse completamente en consola/JUnit.
- **`taller.viewmodel`** no importa FXGL ni `javafx.scene`; recibe un `Executor` de UI (`Platform::runLater` en producción y `Runnable::run` en pruebas unitarias) garantizando que toda actualización visual ocurra exclusivamente en el hilo de JavaFX.
- **`taller.view`** renderiza entidades FXGL y enlaza controles mediante bindings reactivos sin contener lógica del dominio ni primitivas de sincronización.

---

## Requisitos

- **JDK 25** (el script `./gradlew` detecta automáticamente `/usr/lib/jvm/java-25-openjdk` si `JAVA_HOME` no está definido, o usa el JDK 25 del sistema / toolchain de Gradle).
- No requiere instalar Gradle manualmente: incluye **Gradle Wrapper 9.5.0**.

---

## Compilación, ejecución y pruebas (un solo comando)

```bash
# Ejecutar el simulador gráfico en FXGL
./gradlew run

# Ejecutar la suite completa de pruebas unitarias JUnit 5 (sin interfaz gráfica)
./gradlew test

# Compilar y verificar todo el proyecto
./gradlew build
```

---

## Parámetros configurables y controles en vivo

Antes de iniciar cada corrida, el panel de configuración valida los siguientes parámetros (e incluye tres perfiles rápidos: *Balanceado*, *Cuello en Bahías* y *Cuello en Mostrador*):

| Parámetro | Rango válido | Valor por defecto | Rol en la simulación |
| :--- | :--- | :--- | :--- |
| **Total de vehículos** | `1 - 100` | `12` | Cantidad de hilos `VehiculoActor` que llegarán en la jornada. |
| **Mecánicos concurrentes** | `1 - 12` | `3` | Hilos `MecanicoActor` simultáneos atendiendo bahías. |
| **Almacenistas concurrentes** | `1 - 10` | `2` | Hilos `AlmacenistaActor` surtiendo pedidos en bodega. |
| **Capacidad de bahías (`Semaphore`)** | `1 - 8` | `3` | Número de permisos del `Semaphore(N, true)` en `ZonaBahias`. |
| **Capacidad del mostrador (`Monitor`)** | `1 - 10` | `3` | Tamaño máximo de la cola de pedidos y bandeja de entregas en `MostradorRefacciones`. |
| **Intervalo medio de llegada** | `20 - 10000 ms` | `650 ms` | Tiempo base entre arribos sucesivos de vehículos. |
| **Tiempo base mecánico** | `30 - 15000 ms` | `1200 ms` | Duración base de diagnóstico e instalación en bahía. |
| **Tiempo base almacén** | `20 - 15000 ms` | `850 ms` | Duración base de búsqueda y preparación de cada pieza. |

### Controles interactivos durante la ejecución
- **Iniciar:** valida parámetros, instancia recursos y lanza los hilos virtuales.
- **Pausar / Reanudar:** detiene y continúa todos los hilos en un punto seguro mediante `RelojSimulacion` (`wait()/notifyAll()`), sin emplear métodos obsoletos como `Thread.suspend()`.
- **Velocidad (`0.5×`, `1×`, `2×`, `4×`):** ajusta en vivo el factor de escala temporal incluso a mitad de una reparación.
- **Detener:** cancela órdenes pendientes, cierra monitores, interrumpe y espera (`join`) a todos los hilos dejando **0 hilos activos**.

---

## Documentación adicional

- [Propuesta del Simulador (Sección 4)](docs/Propuesta_Simulador.md)
- [Informe Técnico del Producto (Sección 7)](docs/Informe_Tecnico.md)
