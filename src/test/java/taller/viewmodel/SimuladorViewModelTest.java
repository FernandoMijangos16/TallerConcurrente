package taller.viewmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import taller.model.EstadoSimulacion;
import taller.model.TallerSimulador;

class SimuladorViewModelTest {

    @Test
    void validacionDeParametrosRechazaEntradasInvalidasSinIniciar() {
        TallerSimulador modelo = new TallerSimulador();
        SimuladorViewModel vm = new SimuladorViewModel(modelo, Runnable::run);

        vm.entradaBahiasProperty().set("0");
        assertFalse(vm.aplicarConfiguracion());
        assertFalse(vm.mensajeErrorConfigProperty().get().isBlank());
        assertFalse(vm.iniciarSimulacion());

        vm.entradaBahiasProperty().set("abc");
        assertFalse(vm.aplicarConfiguracion());
        assertTrue(vm.mensajeErrorConfigProperty().get().contains("entero"));

        vm.cargarPresetBalanceado();
        assertEquals("", vm.mensajeErrorConfigProperty().get());
    }

    @Test
    void cicloCompletoEnViewModelSinInterfazGraficaActualizaPropiedadesYResumen() throws Exception {
        TallerSimulador modelo = new TallerSimulador();
        // Inyección de Executor síncrono para probar el ViewModel sin arrancar JavaFX Toolkit
        SimuladorViewModel vm = new SimuladorViewModel(modelo, Runnable::run);

        vm.entradaVehiculosProperty().set("6");
        vm.entradaMecanicosProperty().set("3");
        vm.entradaAlmacenistasProperty().set("2");
        vm.entradaBahiasProperty().set("2");
        vm.entradaMostradorProperty().set("2");
        vm.entradaTiempoLlegadaProperty().set("25");
        vm.entradaTiempoMecanicoProperty().set("50");
        vm.entradaTiempoAlmacenProperty().set("40");

        vm.cambiarVelocidad(4.0);
        assertEquals(4.0, vm.factorVelocidadProperty().get(), 0.01);

        assertTrue(vm.iniciarSimulacion());
        assertFalse(vm.mostrarPanelConfiguracionProperty().get());

        assertTrue(modelo.esperarTerminacion(10_000L));

        assertEquals(EstadoSimulacion.FINALIZADA, vm.estadoSimulacionProperty().get());
        assertEquals(6, vm.vehiculosAtendidosProperty().get());
        assertEquals(0, vm.hilosActivosProperty().get());
        assertEquals(5, vm.getEstadoActoresVivo().size(), "Debe listar los 3 mecánicos y 2 almacenistas");
        assertTrue(vm.mostrarResumenFinalProperty().get());
        vm.cerrarResumenFinal();
        assertFalse(vm.mostrarResumenFinalProperty().get());
        vm.mostrarResumenEstadistico();
        assertTrue(vm.mostrarResumenFinalProperty().get(), "Debe permitir reabrir el resumen estadístico");
        assertTrue(vm.resumenFinalTextoProperty().get().contains("JORNADA COMPLETADA"));
        assertFalse(vm.getBitacoraEventos().isEmpty());
        assertTrue(vm.puedeIniciarProperty().get());
        assertFalse(vm.puedeDetenerProperty().get());
    }

    @Test
    void comandosPausaYDetenerReflejanEstadoObservableCorrectamente() throws Exception {
        TallerSimulador modelo = new TallerSimulador();
        SimuladorViewModel vm = new SimuladorViewModel(modelo, Runnable::run);

        vm.entradaVehiculosProperty().set("15");
        vm.entradaTiempoLlegadaProperty().set("60");
        vm.entradaTiempoMecanicoProperty().set("250");
        vm.entradaTiempoAlmacenProperty().set("200");

        assertTrue(vm.iniciarSimulacion());
        Thread.sleep(60L);

        vm.alternarPausa();
        assertTrue(vm.enPausaProperty().get());
        assertEquals(EstadoSimulacion.PAUSADA, vm.estadoSimulacionProperty().get());

        vm.detenerSimulacion();
        assertEquals(EstadoSimulacion.DETENIDA, vm.estadoSimulacionProperty().get());
        assertTrue(vm.puedeIniciarProperty().get());
        assertEquals(0, modelo.contarHilosActoresVivos());
    }
}
