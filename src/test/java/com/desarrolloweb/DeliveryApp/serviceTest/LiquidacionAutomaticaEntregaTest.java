package com.desarrolloweb.DeliveryApp.serviceTest;

import com.desarrolloweb.DeliveryApp.dto.envio.ConfirmarEntregaRequestDTO;
import com.desarrolloweb.DeliveryApp.entity.*;
import com.desarrolloweb.DeliveryApp.exception.EnvioConflictException;
import com.desarrolloweb.DeliveryApp.repository.*;
import com.desarrolloweb.DeliveryApp.service.EnvioService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LiquidacionAutomaticaEntregaTest {
    @Mock EnvioRepository envioRepository;
    @Mock TarifaCalculadaRepository tarifaRepository;
    @Mock RepartidorRepository repartidorRepository;
    @Mock VehiculoRepository vehiculoRepository;
    @Mock UsuarioRepository usuarioRepository;
    @Mock DireccionRepository direccionRepository;
    @Mock RegistroEtapaDeliveryRepository registroRepository;
    @Mock NotificacionDeliveryRepository notificacionRepository;
    @Mock HistorialGananciaRepository historialGananciaRepository;
    @InjectMocks EnvioService service;

    private Envio envio() {
        Envio e = new Envio();
        e.setIdEnvio(11L);
        e.setRepartidorId(5L);
        e.setEstado(EstadoEnvio.EN_CAMINO);
        e.setCostoEnvio(new BigDecimal("1608.00"));
        return e;
    }

    private ConfirmarEntregaRequestDTO recibido() {
        ConfirmarEntregaRequestDTO dto = new ConfirmarEntregaRequestDTO();
        dto.setRecibido(true);
        dto.setReceptorNombre("Cliente de prueba");
        return dto;
    }

    @Test
    void registraUnaGananciaYActualizaSaldoAlEntregar() {
        Envio e = envio();
        Repartidor repartidor = new Repartidor();
        repartidor.setIdRepartidor(5L);
        repartidor.setSaldoAcumulado(new BigDecimal("500.00"));
        when(envioRepository.buscarParaModificar(11L)).thenReturn(Optional.of(e));
        when(envioRepository.save(any(Envio.class))).thenAnswer(inv -> inv.getArgument(0));
        when(repartidorRepository.buscarParaAsignar(5L)).thenReturn(Optional.of(repartidor));

        service.confirmarEntrega(11L, recibido());

        assertEquals(EstadoEnvio.ENTREGADO, e.getEstado());
        verify(historialGananciaRepository).saveAndFlush(argThat(h ->
                h.getEnvio() == e && h.getRepartidor() == repartidor &&
                h.getMontoLiquidado().compareTo(new BigDecimal("1608.00")) == 0));
        verify(repartidorRepository).save(repartidor);
        assertEquals(0, repartidor.getSaldoAcumulado().compareTo(new BigDecimal("2108.00")));
    }

    @Test
    void nuncaLiquidaDosVecesElMismoEnvio() {
        Envio e = envio();
        when(envioRepository.buscarParaModificar(11L)).thenReturn(Optional.of(e));
        when(envioRepository.save(any(Envio.class))).thenAnswer(inv -> inv.getArgument(0));
        when(historialGananciaRepository.existsByEnvio_IdEnvio(11L)).thenReturn(true);

        service.confirmarEntrega(11L, recibido());

        verify(historialGananciaRepository, never()).saveAndFlush(any());
        verifyNoInteractions(repartidorRepository);
        assertThrows(EnvioConflictException.class, () -> service.confirmarEntrega(11L, recibido()));
    }

    @Test
    void noLiquidaSiElEnvioNoEstaEnCamino() {
        Envio e = envio();
        e.setEstado(EstadoEnvio.REPARTIDOR_ASIGNADO);
        when(envioRepository.buscarParaModificar(11L)).thenReturn(Optional.of(e));
        assertThrows(EnvioConflictException.class, () -> service.confirmarEntrega(11L, recibido()));
        verifyNoInteractions(historialGananciaRepository, repartidorRepository);
    }

    @Test
    void rechazaEntregasSinImporteYNoRegistraGanancia() {
        Envio e = envio();
        e.setCostoEnvio(null);
        when(envioRepository.buscarParaModificar(11L)).thenReturn(Optional.of(e));
        when(envioRepository.save(any(Envio.class))).thenAnswer(inv -> inv.getArgument(0));
        assertThrows(EnvioConflictException.class, () -> service.confirmarEntrega(11L, recibido()));
        verify(historialGananciaRepository, never()).saveAndFlush(any());
        verifyNoInteractions(repartidorRepository);
    }
}
