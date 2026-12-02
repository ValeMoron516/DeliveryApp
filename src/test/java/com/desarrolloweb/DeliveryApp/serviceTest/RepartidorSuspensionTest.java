package com.desarrolloweb.DeliveryApp.serviceTest;

import com.desarrolloweb.DeliveryApp.dto.repartidor.RepartidorResponseDTO;
import com.desarrolloweb.DeliveryApp.entity.Repartidor;
import com.desarrolloweb.DeliveryApp.exception.EnvioConflictException;
import com.desarrolloweb.DeliveryApp.repository.*;
import com.desarrolloweb.DeliveryApp.service.RepartidorService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@ExtendWith(MockitoExtension.class)
class RepartidorSuspensionTest {
    @Mock RepartidorRepository repartidorRepository;
    @Mock UsuarioRepository usuarioRepository;
    @Mock EnvioRepository envioRepository;
    @Mock VehiculoRepository vehiculoRepository;
    @InjectMocks RepartidorService service;

    private Repartidor perfil(boolean suspendido) {
        Repartidor r = new Repartidor();
        r.setIdRepartidor(7L);
        r.setEstadoSolicitud("APROBADA");
        r.setSuspendido(suspendido);
        return r;
    }

    @Test void suspenderUnRepartidorAprobado() {
        Repartidor r = perfil(false);
        when(repartidorRepository.buscarParaAsignar(7L)).thenReturn(Optional.of(r));
        when(repartidorRepository.save(r)).thenReturn(r);
        RepartidorResponseDTO result = service.suspender(7L,"Incumplimiento de normas");
        assertTrue(result.isSuspendido());
        assertFalse(result.isPuedeRecibirEnvios());
        assertEquals("Incumplimiento de normas", result.getMotivoSuspension());
    }
    @Test void suspenderConEnvioActivoNoPermitido() {
        Repartidor r = perfil(false);
        when(repartidorRepository.buscarParaAsignar(7L)).thenReturn(Optional.of(r));
        when(envioRepository.existsByRepartidorIdAndEstadoIn(eq(7L), anyCollection())).thenReturn(true);
        assertThrows(EnvioConflictException.class, () -> service.suspender(7L,"Motivo"));
        verify(repartidorRepository, never()).save(any());
    }
    @Test void rehabilitarNoBorraPerfil() {
        Repartidor r = perfil(true);
        r.setMotivoSuspension("Prueba");
        when(repartidorRepository.buscarParaAsignar(7L)).thenReturn(Optional.of(r));
        when(repartidorRepository.save(r)).thenReturn(r);
        RepartidorResponseDTO result = service.rehabilitar(7L);
        assertFalse(result.isSuspendido());
        assertEquals("Prueba", result.getMotivoSuspension());
    }
    @Test void motivoObligatorio() {
        assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> service.suspender(7L,"  "));
        verifyNoInteractions(repartidorRepository);
    }
}
