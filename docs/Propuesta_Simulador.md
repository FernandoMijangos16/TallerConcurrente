# Propuesta del Simulador Concurrente · Corte 03

- **Asignatura:** Programación Concurrente
- **Estudiante:** Fernando Manuel Mijangos Rodríguez (`233373`)
- **Dominio elegido:** Taller Mecánico Automotriz Concurrente
- **Tecnologías:** Java 25 (Hilos Virtuales) + FXGL 25.0.1 + JavaFX + Gradle + JUnit 5

---

## 1. Descripción del ambiente

El proyecto simula la operación en tiempo real de un **Taller Mecánico Automotriz** donde múltiples vehículos ingresan de manera concurrente buscando diagnóstico y reparación mecánica con reemplazo de refacciones. El taller cuenta con un número físico limitado de **bahías hidráulicas de servicio**, un área de **guardia/despacho de mecánicos** y un **mostrador conectado a la bodega de refacciones** con capacidad de almacenamiento acotada tanto para órdenes pendientes como para piezas listas para instalar.

### Ciclo de vida resumido por actor
1. **Vehículo (Cliente):** llega al taller → hace fila si todas las bahías están ocupadas → adquiere permiso de una bahía libre → registra su orden despertando a un mecánico disponible → espera pasivamente en la bahía mientras es diagnosticado y reparado → libera la bahía en un bloque `finally` y sale por el carril de entrega.
2. **Mecánico:** permanece descansando en la guardia si no hay vehículos estacionados → despierta al llegar una orden → acude a la bahía y diagnostica la falla → deposita un pedido de refacción en el mostrador (esperando si el buffer está lleno) → recoge su refacción específica cuando el almacén la coloca en la bandeja de entregas → instala la pieza, concluye la orden y vuelve por el siguiente vehículo.
3. **Almacenista:** espera pasivamente junto al mostrador mientras no existan pedidos → toma el siguiente pedido FIFO liberando espacio en el buffer → busca y prepara la pieza en los estantes de bodega → coloca la refacción terminada en la bandeja acotada de entregas y notifica a los mecánicos en espera.

---

## 2. Actores y diagramas de estados

El simulador modela **3 tipos de actores concurrentes**, donde cada instancia se ejecuta en su propio hilo virtual (`Thread.ofVirtual()`), permitiendo múltiples instancias simultáneas configurables antes de iniciar.

### 2.1 Actor 1: `VehiculoActor`
```mermaid
stateDiagram-v2
    [*] --> LLEGANDO
    LLEGANDO --> ESPERANDO_BAHIA : Solicita permiso en ZonaBahias
    ESPERANDO_BAHIA --> ESPERANDO_MECANICO : Semaphore.acquire() exitoso
    ESPERANDO_MECANICO --> EN_DIAGNOSTICO : Mecanico toma OrdenServicio
    EN_DIAGNOSTICO --> ESPERANDO_REFACCION : Falla diagnosticada
    ESPERANDO_REFACCION --> EN_REPARACION : Refaccion recibida
    EN_REPARACION --> ATENDIDO : Orden completada y Semaphore.release()
    ESPERANDO_BAHIA --> CANCELADO : Detencion ordenada
    ESPERANDO_MECANICO --> CANCELADO : Detencion ordenada
    ATENDIDO --> [*]
    CANCELADO --> [*]
```

### 2.2 Actor 2: `MecanicoActor`
```mermaid
stateDiagram-v2
    [*] --> DESCANSANDO
    DESCANSANDO --> DIAGNOSTICANDO : Despierta al llegar OrdenServicio
    DIAGNOSTICANDO --> SOLICITANDO_REFACCION : Deposita pedido en Mostrador
    SOLICITANDO_REFACCION --> ESPERANDO_REFACCION : Espera su idPedido listo
    ESPERANDO_REFACCION --> REPARANDO : Recoge pieza de bandeja
    REPARANDO --> DESCANSANDO : Finaliza orden y busca siguiente
    DESCANSANDO --> FINALIZADO : Fin de jornada o boton Detener
    FINALIZADO --> [*]
```

### 2.3 Actor 3: `AlmacenistaActor`
```mermaid
stateDiagram-v2
    [*] --> ESPERANDO_PEDIDO
    ESPERANDO_PEDIDO --> BUSCANDO_REFACCION : Toma pedido del buffer
    BUSCANDO_REFACCION --> ENTREGANDO_REFACCION : Pieza localizada en estanteria
    ENTREGANDO_REFACCION --> ESPERANDO_PEDIDO : Coloca pieza en bandeja acotada
    ESPERANDO_PEDIDO --> FINALIZADO : Cierre del mostrador o Detener
    FINALIZADO --> [*]
```

---

## 3. Recursos compartidos

| Recurso compartido | Capacidad configurable | Actores que acceden | Propósito en el dominio |
| :--- | :--- | :--- | :--- |
| **`ZonaBahias`** (Bahías hidráulicas) | `1 .. 8` bahías (por defecto `3`) | `VehiculoActor` (adquiere/libera), `MecanicoActor` (trabaja en ella) | Limita cuántos vehículos pueden estar físicamente dentro del taller recibiendo atención al mismo tiempo. |
| **`DespachoTaller` y `OrdenServicio`** | Cola FIFO de vehículos en bahía (`<= N` bahías) | `VehiculoActor` (registra orden y espera conclusión), `MecanicoActor` (toma orden y notifica cierre) | Coordina la asignación de mecánicos en guardia a vehículos recién estacionados sin espera activa. |
| **`MostradorRefacciones`** (Cola de pedidos + Bandeja de entregas) | `1 .. 10` espacios por buffer (por defecto `3`) | `MecanicoActor` (produce pedidos y recoge su entrega), `AlmacenistaActor` (consume pedidos y produce entregas) | Regula el intercambio acotado de solicitudes de piezas y refacciones surtidas entre área técnica y bodega. |
| **`RelojSimulacion`** | Global a la corrida | Todos los actores y comandos del usuario | Coordina puntos seguros de pausa/reanudación, factor de velocidad en vivo (`0.5×` a `4×`) y detención limpia. |

---

## 4. Problemas clásicos de concurrencia identificados

1. **Capacidad limitada / Conteo de unidades idénticas**
   - **Dónde ocurre:** Ingreso de múltiples `VehiculoActor` a las `N` bahías hidráulicas de `ZonaBahias`.
   - **Mecanismo de solución:** `java.util.concurrent.Semaphore(capacidadBahias, true)` (modo justo FIFO) con liberación obligatoria en bloque `finally`.
   - **Criterios de verificación:** (1) nunca hay más de `N` vehículos ocupando bahías simultáneamente; (2) ningún permiso se pierde aunque un hilo sea interrumpido; (3) los vehículos ingresan respetando orden de llegada sin inanición.

2. **Productor-Consumidor con buffer acotado doble**
   - **Dónde ocurre:** En `MostradorRefacciones`, primero cuando los mecánicos depositan solicitudes en `colaPedidos` para los almacenistas, y luego cuando los almacenistas colocan las piezas preparadas en `bandejaEntregas` para que el mecánico solicitante las recoja.
   - **Mecanismo de solución:** Monitor explícito con `ReentrantLock(true)` y cuatro variables de condición (`pedidosNoLleno`, `pedidosNoVacio`, `entregasNoLleno`, `entregaDisponible`), evaluando cada espera dentro de un ciclo `while`.
   - **Criterios de verificación:** (1) ninguno de los dos buffers supera jamás su capacidad `K`; (2) ningún almacenista toma un pedido inexistente; (3) ninguna refacción se pierde, se duplica ni es tomada por un mecánico equivocado.

3. **Barbero Dormilón (Sleeping Barber)**
   - **Dónde ocurre:** En `DespachoTaller`, cuando no hay vehículos estacionados esperando diagnóstico y los hilos `MecanicoActor` descansan en la sala de guardia hasta que un `VehiculoActor` ingresa a una bahía.
   - **Mecanismo de solución:** Monitor intrínseco con `synchronized`, `wait()` dentro de ciclo `while` y `notifyAll()`.
   - **Criterios de verificación:** (1) los mecánicos en descanso consumen 0 % de CPU (sin *busy-waiting*); (2) la llegada de un vehículo despierta de inmediato a un mecánico disponible; (3) al cerrar la jornada todos los mecánicos despiertan y terminan ordenadamente.

---

## 5. Mapa de sincronización

| Recurso compartido | Mecanismo empleado | Primitivas Java | Actores involucrados | Problema que resuelve |
| :--- | :--- | :--- | :--- | :--- |
| `ZonaBahias` | **Semáforo contador justo** | `Semaphore(N, true)` (`acquire` / `release` en `finally`) | `VehiculoActor` | Exclusión por capacidad limitada de `N` bahías físicas e inanición cero. |
| `MostradorRefacciones` | **Monitor explícito** | `ReentrantLock(true)` + 4 `Condition` (`await` en `while` / `signalAll`) | `MecanicoActor` ⇄ `AlmacenistaActor` | Productor-Consumidor de pedidos y entregas con capacidad limitada. |
| `DespachoTaller` / `OrdenServicio` | **Monitor intrínseco** | `synchronized` + `wait()` en `while` + `notifyAll()` | `VehiculoActor` ⇄ `MecanicoActor` | Barbero Dormilón y espera pasiva del cliente hasta concluir su reparación. |
| `RelojSimulacion` | **Monitor intrínseco** | `synchronized` + `wait(ms)` / `notifyAll()` + `volatile` | Todos los actores + `SimuladorViewModel` | Pausa segura (sin `Thread.suspend()`), escala de velocidad en vivo y apagado limpio. |

---

## 6. Bocetos de interfaz (Configuración y Simulación FXGL)

### 6.1 Boceto de Pantalla de Configuración (Modal inicial con validación)
```text
+----------------------------------------------------------------------------------+
|  Configuración de Parámetros del Simulador                                       |
|  Perfiles rápidos: [ Balanceado ] [ Cuello en Bahías ] [ Cuello en Mostrador ]   |
|  ------------------------------------------------------------------------------  |
|  Total de vehículos (1 - 100):           [  12  ]                                |
|  Mecánicos concurrentes (1 - 12):        [   3  ]                                |
|  Almacenistas concurrentes (1 - 10):     [   2  ]                                |
|  Bahías de servicio - Semaphore (1 - 8): [   3  ]                                |
|  Capacidad mostrador - Monitor (1 - 10): [   3  ]                                |
|  Intervalo medio de llegada (ms):        [  650 ]                                |
|  Tiempo base mecánico (ms):              [ 1200 ]                                |
|  Tiempo base almacén (ms):               [  850 ]                                |
|                                                                                  |
|  [ Mensaje de validación en rojo si algún valor está fuera de rango ]            |
|                                      [ Aplicar y ver taller ] [ ▶ Iniciar ]      |
+----------------------------------------------------------------------------------+
```

### 6.2 Boceto de Pantalla Principal de Simulación en Tiempo Real (FXGL `1280×760`)
```text
+---------------------------------------------------------------------------------------------------+
| TALLER MECÁNICO CONCURRENTE (En ejecución)   [Parámetros] [▶ Iniciar] [⏸ Pausar] [⏹ Detener] 0.5x 1x 2x 4x |
+------------------+---------------------------+----------------------------------+-----------------+
| 1. ENTRADA/FILA  | 2. BAHÍAS (SEMAPHORE)     | 3. GUARDIA (BARBERO DORMILÓN)    | ESTADÍSTICAS    |
| En fila: 2       | Permisos libres: 1 / 3    | Órdenes esperando: 0             | Atendidos: 5/12 |
|                  | +-----------------------+ |  (M#3 Descansando)               | Bahías: 1/3     |
|  [V#6 Fila]      | | BAHÍA #1 · OCUPADA    | +----------------------------------+ Espera bahía:   |
|  [V#7 Fila]      | |  [V#4]  <->  (M#1)    | | 4. MOSTRADOR Y BODEGA (MONITOR)  |   310 ms        |
|                  | +-----------------------+ | Pedidos (2/3): [P#4][P#5][Vacío] | Uso Bahías: 78% |
|                  | | BAHÍA #2 · OCUPADA    | | Entregas(1/3): [R#3][Vacío][Vac] |-----------------|
|                  | |  [V#5]  <->  (M#2)    | | +------------------------------+ | BITÁCORA VIVO   |
|                  | +-----------------------+ | | ESTANTERÍA DE BODEGA         | | [04.2s] V#5...  |
|                  | | BAHÍA #3 · LIBRE      | | |   (A#1 Buscando) (A#2 Esp.)  | | [03.9s] M#1...  |
|                  | +-----------------------+ | +------------------------------+ | [03.1s] A#2...  |
+------------------+---------------------------+----------------------------------+-----------------+
| 5. SALIDA DE VEHÍCULOS REPARADOS:   [V#1 Listo ✓]  [V#2 Listo ✓]  [V#3 Listo ✓]                   |
+---------------------------------------------------------------------------------------------------+
```
