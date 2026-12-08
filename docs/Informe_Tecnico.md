# Informe Técnico del Producto · Simulador Concurrente (Corte 03)

- **Proyecto:** Simulador Concurrente de Taller Mecánico Automotriz
- **Asignatura:** Programación Concurrente
- **Estudiante:** Fernando Manuel Mijangos Rodríguez (`233373`)
- **Stack técnico:** Java 25 (Hilos Virtuales) · FXGL 25.0.1 · JavaFX 25.0.1 · Gradle 9.5 · JUnit 5

---

## 1. Descripción del ambiente, actores y diagramas de estados

El sistema modela un **Taller Mecánico Automotriz** en el que múltiples clientes llegan con sus vehículos solicitando diagnóstico mecánico e instalación de una refacción específica (`BALATAS_FRENO`, `FILTRO_ACEITE`, `KIT_BUJIAS`, `BATERIA_12V` o `AMORTIGUADOR`). Cada actor del ambiente se ejecuta en su propio **hilo virtual independiente** (`Thread.ofVirtual()`), permitiendo decenas de actores simultáneos con sobrecarga mínima de memoria.

### Actores modelados
1. **`VehiculoActor` (Cliente):** compite por una bahía libre, registra su orden de servicio, espera pasivamente a que concluya su reparación y libera la bahía antes de retirarse.
2. **`MecanicoActor`:** duerme en la sala de guardia cuando no hay vehículos en espera, diagnostica el vehículo asignado, solicita la pieza necesaria en el mostrador de refacciones, recoge su entrega y finaliza la reparación.
3. **`AlmacenistaActor`:** consume pedidos pendientes del mostrador, localiza y prepara la pieza en estantería y la deposita en la bandeja acotada de entregas listas.

### Diagramas de estados de los actores

```mermaid
stateDiagram-v2
    direction LR
    [*] --> LLEGANDO
    LLEGANDO --> ESPERANDO_BAHIA
    ESPERANDO_BAHIA --> ESPERANDO_MECANICO : Semaphore.acquire()
    ESPERANDO_MECANICO --> EN_DIAGNOSTICO : Mecanico asignado
    EN_DIAGNOSTICO --> ESPERANDO_REFACCION : Pedido en mostrador
    ESPERANDO_REFACCION --> EN_REPARACION : Pieza recibida
    EN_REPARACION --> ATENDIDO : Semaphore.release() en finally
    ESPERANDO_BAHIA --> CANCELADO : Detener (interrupt)
    ESPERANDO_MECANICO --> CANCELADO : Detener (orden cancelada)
    EN_REPARACION --> CANCELADO : Detener (release() en finally)
    ATENDIDO --> [*]
    CANCELADO --> [*]
```

```mermaid
stateDiagram-v2
    direction LR
    [*] --> DESCANSANDO
    DESCANSANDO --> DIAGNOSTICANDO : tomarSiguienteOrden()
    DIAGNOSTICANDO --> SOLICITANDO_REFACCION : depositarPedido()
    SOLICITANDO_REFACCION --> ESPERANDO_REFACCION : recogerRefaccion(id)
    ESPERANDO_REFACCION --> REPARANDO : Pieza lista
    REPARANDO --> DESCANSANDO : finalizarOrden()
    DESCANSANDO --> FINALIZADO : Cierre ordenado
    FINALIZADO --> [*]
```

```mermaid
stateDiagram-v2
    direction LR
    [*] --> ESPERANDO_PEDIDO
    ESPERANDO_PEDIDO --> BUSCANDO_REFACCION : tomarSiguientePedido()
    BUSCANDO_REFACCION --> ENTREGANDO_REFACCION : colocarRefaccionLista()
    ENTREGANDO_REFACCION --> ESPERANDO_PEDIDO : signalAll()
    ESPERANDO_PEDIDO --> FINALIZADO : Cierre ordenado
    FINALIZADO --> [*]
```

---

## 2. Recursos compartidos y problemas clásicos resueltos

| Recurso compartido | Capacidad | Problema clásico | Cómo ocurre en el taller |
| :--- | :--- | :--- | :--- |
| **`ZonaBahias`** | `N` bahías (`1..8`) | **Exclusión y conteo de unidades idénticas** | Si las `N` bahías están ocupadas, los nuevos vehículos deben formar fila hasta que otro vehículo concluya y libere su bahía. |
| **`MostradorRefacciones`** | `K` espacios en pedidos y `K` en entregas (`1..10`) | **Productor-Consumidor con buffer acotado** | Los mecánicos producen pedidos y esperan si el mostrador está lleno; los almacenistas consumen pedidos (esperan si está vacío) y colocan entregas en una bandeja también limitada. |
| **`DespachoTaller` + `OrdenServicio`** | Hasta `N` órdenes simultáneas | **Barbero Dormilón y sincronización cliente-servidor** | Cuando no hay vehículos estacionados, los mecánicos duermen sin consumir CPU y despiertan en cuanto un vehículo ocupa bahía y registra su orden. |

---

## 3. Mapa de sincronización y fragmentos clave de código

| Clase (`taller.model`) | Mecanismo | Primitiva utilizada | Actores involucrados | Justificación de diseño |
| :--- | :--- | :--- | :--- | :--- |
| `ZonaBahias` | Semáforo contador justo | `new Semaphore(capacidad, true)` | Vehículos (adquieren y liberan); mecánicos solo registran en qué bahía trabajan | Modela de forma exacta `N` recursos físicos intercambiables (bahías hidráulicas) garantizando orden FIFO. |
| `MostradorRefacciones` | Monitor explícito | `ReentrantLock(true)` + 4 `Condition` | Mecánicos (producen pedidos, consumen su pieza) y almacenistas (consumen pedidos, producen piezas) | Permite separar condiciones independientes (`pedidosNoLleno`, `pedidosNoVacio`, `entregasNoLleno`, `entregaDisponible`) sobre estado encapsulado. |
| `DespachoTaller` | Monitor intrínseco | `synchronized`, `wait()`, `notifyAll()` | Vehículos (registran orden y despiertan) y mecánicos (duermen hasta que hay orden) | Encapsula la cola de atención del Barbero Dormilón. |
| `OrdenServicio` | Monitor intrínseco | `synchronized`, `wait()`, `notifyAll()` | Un vehículo (espera) y el mecánico asignado (concluye la orden) | Espera pasiva de cada vehículo hasta que termina su reparación, sin espera activa. |
| `RelojSimulacion` | Monitor intrínseco | `synchronized`, `wait(ms)`, `notifyAll()` | Todos los actores y el coordinador de llegadas | Detiene a todos los actores en puntos seguros al pausar y reescala los tiempos en vivo sin usar `Thread.suspend()`. |

### 3.1 Fragmento de Semáforo con liberación garantizada en `finally` (`VehiculoActor` + `ZonaBahias`)
```java
// En ZonaBahias.java: semáforo contador justo con N permisos
this.semaforoBahias = new Semaphore(capacidad, true);

// En VehiculoActor.java: adquisición y liberación estricta en bloque finally
int indiceBahia = zonaBahias.adquirirBahia(idVehiculo, inicioEsperaBahiaMs);
try {
    reloj.esperarPuntoSeguro();
    OrdenServicio orden = new OrdenServicio(idVehiculo, indiceBahia, fallaRequerida);
    despacho.registrarOrden(orden);
    orden.esperarConclusion();
} finally {
    zonaBahias.liberarBahia(indiceBahia, idVehiculo, reloj.tiempoEfectivoMs());
}
```

### 3.2 Fragmento de Monitor explícito con espera en ciclo `while` (`MostradorRefacciones`)
```java
public PedidoRefaccion depositarPedido(int idVehiculo, int idMecanico, TipoRefaccion tipo, long ahoraMs)
        throws InterruptedException {
    lock.lockInterruptibly();
    try {
        while (colaPedidos.size() >= capacidad && activo) {
            pedidosNoLleno.await();
        }
        if (!activo) {
            throw new InterruptedException("Mostrador cerrado al depositar pedido.");
        }
        PedidoRefaccion pedido = new PedidoRefaccion(++secuenciaPedidos, idVehiculo, idMecanico, tipo, ahoraMs);
        colaPedidos.addLast(pedido);
        totalPedidosGenerados++;
        pedidosNoVacio.signalAll();
        return pedido;
    } finally {
        lock.unlock();
    }
}
```

### 3.3 Fragmento de Monitor intrínseco Barbero Dormilón (`DespachoTaller`)
```java
public synchronized OrdenServicio tomarSiguienteOrden(int idMecanico) throws InterruptedException {
    while (colaAtencion.isEmpty() && !cierreSolicitado) {
        wait();
    }
    if (colaAtencion.isEmpty()) {
        return null;
    }
    OrdenServicio orden = colaAtencion.removeFirst();
    orden.asignarMecanico(idMecanico);
    return orden;
}
```

### 3.4 Fragmento de Monitor intrínseco por orden (`OrdenServicio`)
El vehículo duerme en su propia orden hasta que el mecánico la concluye; al detener la simulación, `cancelar()` lo despierta para que libere su bahía.
```java
public synchronized void esperarConclusion() throws InterruptedException {
    while (!completada && !cancelada) {
        wait();
    }
    if (cancelada && !completada) {
        throw new InterruptedException("Orden de servicio cancelada para vehículo #" + idVehiculo);
    }
}

public synchronized void marcarCompletada() {
    this.completada = true;
    notifyAll();
}
```

### 3.5 Fragmento de Monitor de pausa segura (`RelojSimulacion`)
Los actores no usan `Thread.sleep()` ni `Thread.suspend()`: en cada punto seguro esperan mientras la simulación está en pausa, y `reanudar()` / `detener()` los despiertan con `notifyAll()`.
```java
public void esperarPuntoSeguro() throws InterruptedException {
    synchronized (this) {
        while (pausado && activo) {
            wait();
        }
        if (!activo || Thread.currentThread().isInterrupted()) {
            throw new InterruptedException("Simulación detenida");
        }
    }
}

public synchronized void reanudar() {
    if (pausado) {
        acumuladoPausaNano += (System.nanoTime() - inicioPausaActualNano);
        pausado = false;
        notifyAll();
    }
}
```

---

## 4. Arquitectura MVVM y Patrón Observer

### 4.1 Diagrama de clases por capa (`View -> ViewModel -> Model`)

```mermaid
classDiagram
    namespace taller_model {
        class SimulacionListener {
            <<interface>>
            +onSnapshotActualizado(SnapshotTaller)
            +onEventoRegistrado(EventoSimulacion)
            +onSimulacionFinalizada(EstadisticasTaller, boolean)
        }
        class TallerSimulador {
            +configurar(ParametrosSimulacion)
            +iniciar()
            +pausar()
            +reanudar()
            +cambiarVelocidad(double)
            +detener()
        }
        class ZonaBahias {
            -Semaphore semaforoBahias
            +adquirirBahia(int, long) int
            +liberarBahia(int, int, long)
        }
        class MostradorRefacciones {
            -ReentrantLock lock
            -Condition pedidosNoLleno
            -Condition pedidosNoVacio
            +depositarPedido(...) PedidoRefaccion
            +tomarSiguientePedido() PedidoRefaccion
            +colocarRefaccionLista(...) RefaccionLista
            +recogerRefaccion(int) RefaccionLista
        }
        class DespachoTaller {
            +registrarOrden(OrdenServicio)
            +tomarSiguienteOrden(int) OrdenServicio
        }
    }

    namespace taller_viewmodel {
        class SimuladorViewModel {
            -Executor uiExecutor
            +iniciarSimulacion() boolean
            +alternarPausa()
            +cambiarVelocidad(double)
            +detenerSimulacion()
        }
    }

    namespace taller_view {
        class EscenaTallerFXGL
        class PanelControlesFXGL
        class ActorVisualComponent
    }

    namespace taller_app {
        class TallerApp
        class Launcher
    }

    SimuladorViewModel ..|> SimulacionListener
    SimuladorViewModel --> TallerSimulador
    TallerSimulador --> ZonaBahias
    TallerSimulador --> MostradorRefacciones
    TallerSimulador --> DespachoTaller
    EscenaTallerFXGL --> SimuladorViewModel
    PanelControlesFXGL --> SimuladorViewModel
    EscenaTallerFXGL --> ActorVisualComponent
    TallerApp --> TallerSimulador
    TallerApp --> SimuladorViewModel
    TallerApp --> EscenaTallerFXGL
    TallerApp --> PanelControlesFXGL
    Launcher --> TallerApp
```

### 4.2 Diagrama de secuencia de un evento concurrente (Hilo de Actor → Hilo JavaFX)

```mermaid
sequenceDiagram
    participant VA as Hilo Virtual (VehiculoActor)
    participant ZB as ZonaBahias (Semaphore)
    participant TS as TallerSimulador (Model)
    participant VM as SimuladorViewModel (Observer)
    participant FX as Hilo JavaFX (Platform.runLater)
    participant VW as EscenaTallerFXGL (View)

    VA->>ZB: adquirirBahia(idVehiculo)
    ZB-->>VA: indiceBahia (permiso concedido)
    VA->>TS: actualizarEstadoVehiculo(ESPERANDO_MECANICO)
    TS->>TS: construir SnapshotTaller inmutable
    TS->>VM: onSnapshotActualizado(snapshot)
    VM->>VM: coalescer en AtomicReference
    VM->>FX: uiExecutor.execute(drenarSnapshotsPendientes)
    FX->>VM: actualizar propiedades JavaFX observables
    VM-->>VW: ChangeListener de snapshotActualProperty
    VW->>VW: actualizar tarjeta de bahía y destino de Entity FXGL
```

---

## 5. Prevención de condiciones de carrera, interbloqueos e inanición

1. **Sin condiciones de carrera (*Race Conditions*):**
   - Todo estado mutable de los recursos compartidos (`colaPedidos`, `bandejaEntregas`, `vehiculoEnBahia`, `colaAtencion`) es `private` y solo se lee o modifica bajo exclusión mutua (`ReentrantLock` o `synchronized`).
   - Los contadores de estadísticas se actualizan con variables atómicas (`AtomicInteger`, `AtomicLong`, `accumulateAndGet`) y las fotografías enviadas a los observadores (`SnapshotTaller`, `EstadisticasTaller`, `PedidoRefaccion`) son `record`s inmutables con copias defensivas (`List.copyOf(...)`).
   - La interfaz gráfica nunca es tocada desde hilos de actores: `SimuladorViewModel` canaliza todo cambio por `uiExecutor` (`Platform::runLater`).

2. **Sin interbloqueos (*Deadlocks* — ruptura de condiciones de Coffman):**
   - **Sin espera circular (*No Circular Wait*):** Ningún método de `ZonaBahias`, `DespachoTaller` o `MostradorRefacciones` invoca otro monitor mientras sostiene su propio cerrojo; cada sección crítica adquiere un único lock y lo libera antes de notificar observadores.
   - **Ausencia de bloqueo cruzado en el mostrador:** En `MostradorRefacciones`, cada mecánico deposita a lo sumo **un** pedido y pasa de inmediato a consumir su entrega (`recogerRefaccion`), liberando el lock durante `await()`. Así, un consumidor de `bandejaEntregas` jamás queda reteniendo espacio mientras espera producir en `colaPedidos`.
   - **Apagado seguro:** `detener()` cierra todos los monitores (`signalAll()` / `notifyAll()`) e interrumpe los hilos virtuales (`lockInterruptibly()`), rompiendo cualquier espera indefinida.

3. **Sin inanición (*Starvation*):**
   - Tanto `ZonaBahias` (`new Semaphore(capacidad, true)`) como `MostradorRefacciones` (`new ReentrantLock(true)`) activan la **política de equidad FIFO (`fair = true`)**, otorgando permisos y acceso en estricto orden de llegada.
   - `DespachoTaller` atiende órdenes mediante una cola FIFO (`ArrayDeque::removeFirst`), evitando que vehículos recientes adelanten indefinidamente a los que llegaron antes.

---

## 6. Evidencias y análisis experimental de configuraciones

Se ejecutaron los tres perfiles predefinidos del panel de configuración a velocidad `4×` (la máxima disponible en la interfaz). Cada configuración se corrió **3 veces** sobre el modelo (`TallerSimulador`, sin interfaz gráfica) y la tabla muestra el promedio; la variación entre corridas fue menor a ±4 ms en las esperas y a ±0.5 % en las ocupaciones. Los tiempos son milisegundos reales a `4×`, descontando pausas. En todas las corridas los hilos vivos al terminar fueron `0`.

| Métrica medida | Config. 1: **Balanceado** (`3 bahías, 3 mec, 2 alm, cap=3, 12 veh`) | Config. 2: **Cuello en Bahías** (`2 bahías, 4 mec, 3 alm, cap=4, 16 veh`) | Config. 3: **Cuello en Mostrador** (`4 bahías, 4 mec, 1 alm, cap=2, 16 veh`) |
| :--- | :---: | :---: | :---: |
| **Vehículos atendidos** | `12 / 12` | `16 / 16` | `16 / 16` |
| **Espera prom. por bahía** | `75.0 ms` (máx `179 ms`) | **`1127.5 ms`** (máx `2274 ms`) | `968.4 ms` (máx `2500 ms`) |
| **Espera prom. por refacción** | `215.5 ms` | `176.9 ms` | **`995.5 ms`** |
| **Estancia prom. total** | `656.5 ms` | `1715.0 ms` | `2264.9 ms` |
| **Ocupación de bahías (`Semaphore`)** | `84.2 %` | **`96.7 %`** | `87.0 %` |
| **Ocupación de mecánicos** | `80.5 %` | `46.3 %` | `85.4 %` |
| **Ocupación de almacenistas** | `49.9 %` | `20.6 %` | **`94.8 %`** |
| **Duración de la jornada** | `≈ 2.6 s` | `≈ 4.6 s` | `≈ 5.8 s` |

### Análisis de resultados
- **Configuración 1 (Balanceada):** la tasa de servicio de bahías y almacén absorbe el flujo de llegadas con esperas mínimas (`75.0 ms` en fila de bahía) y alta utilización productiva (`84.2 %` en bahías y `80.5 %` en mecánicos).
- **Configuración 2 (Cuello en Bahías — `Semaphore`):** al reducir los permisos del `Semaphore` a `2` teniendo `4` mecánicos, las bahías operan prácticamente al límite (`96.7 %`), la fila exterior eleva la espera unas **15 veces** (`1127.5 ms`) y al menos `2` mecánicos permanecen siempre durmiendo en `DespachoTaller` (`46.3 %` de uso), comprobando que la capacidad física de bahías limita el paralelismo efectivo.
- **Configuración 3 (Cuello en Mostrador/Almacén — `Monitor`):** con `4` bahías y `4` mecánicos pero solo `1` almacenista y buffer de `2`, el almacenista se satura al **`94.8 %`** y la espera de refacciones se multiplica por más de **4** (`995.5 ms`). Al tardar más cada reparación, los vehículos retienen más tiempo su permiso de bahía y propagan contrapresión (*backpressure*) hacia la fila de entrada (`968.4 ms` de espera por bahía aun teniendo 4).

> **Espacio para capturas de pantalla en la entrega final:**
> 1. Ejecutar `./gradlew run`, seleccionar el perfil **Cuello en Bahías**, iniciar y tomar captura mostrando la fila de vehículos y las 2 bahías ocupadas.
> 2. Seleccionar el perfil **Cuello en Mostrador**, iniciar y tomar captura mostrando las celdas del mostrador llenas y el resumen estadístico al concluir.

---

## 7. Pruebas unitarias realizadas, conclusiones y dificultades

### Suite de pruebas automatizadas (JUnit 5 — 13 pruebas aprobadas sin UI)
- **`ZonaBahiasTest`:** somete el `Semaphore` a 24 hilos virtuales simultáneos verificando que jamás excede `N` ocupantes y que la interrupción en cola mantiene íntegros los permisos.
- **`MostradorRefaccionesTest`:** verifica con 5 mecánicos concurrentes y 2 almacenistas sobre un buffer de tamaño `2` que no se pierde ni duplica ningún pedido y que nunca se rebasa la capacidad.
- **`DespachoTallerTest`:** valida el despertar del mecánico en el problema del Barbero Dormilón y el desbloqueo ante cancelación.
- **`TallerSimuladorIntegrationTest`:** comprueba corridas completas, pausa segura sin avance espurio, detención con `0` hilos vivos y una prueba estática de arquitectura que garantiza **0 imports prohibidos** en `model/` y `viewmodel/`.
- **`SimuladorViewModelTest`:** inyecta `Runnable::run` como `Executor` para validar entradas inválidas, transiciones de estado, bitácora y estadísticas finales de `SimuladorViewModel` sin requerir interfaz gráfica.

### Dificultades encontradas y cómo se resolvieron
1. **Saturación potencial del hilo de JavaFX a velocidades altas (`4×`):** decenas de hilos virtuales notificaban cambios casi al mismo microsegundo. Se resolvió aplicando coalescencia no bloqueante con `AtomicReference<SnapshotTaller>` en `SimuladorViewModel`, despachando únicamente el estado más reciente hacia `Platform.runLater`.
2. **Orden de capas visuales en FXGL:** `addUINode` dibuja en una capa superior al `GameWorld`. Para que las entidades de vehículos, mecánicos y almacenistas se desplacen visualmente por encima de las tarjetas de bahías y mostradores, el plano del taller se ancló con `zIndex(-100)` y los actores con `zIndex(50)`.
3. **Pausa y velocidad en vivo sin `Thread.suspend()`:** se diseñó `RelojSimulacion` dividiendo las esperas simuladas en rebanadas cortas sobre `wait(pasoRealMs)`, logrando respuesta inmediata tanto al pausar como al cambiar de `0.5×` a `4×` o detener la aplicación.

### Conclusión
Separar estrictamente la concurrencia del dominio (`taller.model`) respecto a la presentación (`taller.viewmodel` + `taller.view`) permitió probar de forma determinista y en milisegundos los mecanismos de exclusión mutua (`Semaphore`) y sincronización condicional (`ReentrantLock`/`Condition` y `synchronized`/`wait`/`notifyAll`), obteniendo a la vez una visualización clara y fluida en FXGL libre de excepciones de hilo gráfico.
