package com.desarrolloweb.DeliveryApp.serviceTest;

import com.desarrolloweb.DeliveryApp.dto.calificacionDelivery.CalificacionDeliveryRequestDTO;
import com.desarrolloweb.DeliveryApp.dto.calificacionDelivery.CalificacionDeliveryResponseDTO;
import com.desarrolloweb.DeliveryApp.entity.*;
import com.desarrolloweb.DeliveryApp.exception.*;
import com.desarrolloweb.DeliveryApp.repository.*;
import com.desarrolloweb.DeliveryApp.service.CalificacionDeliveryService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CalificacionDeliveryModeracionTest {
    @Mock CalificacionDeliveryRepository repository;
    @Mock EnvioRepository envioRepository;
    @Mock RepartidorRepository repartidorRepository;
    @InjectMocks CalificacionDeliveryService service;

    /** Deja listo un envio entregado por el repartidor 8, y que save() devuelva lo que recibe. */
    private void prepararCreacion() {
        Envio envio = new Envio();
        envio.setEstado(EstadoEnvio.ENTREGADO);
        envio.setRepartidorId(8L);
        when(envioRepository.findById(9L)).thenReturn(Optional.of(envio));
        when(repartidorRepository.existsById(8L)).thenReturn(true);
        when(repository.save(any(CalificacionDelivery.class))).thenAnswer(i -> i.getArgument(0));
    }

    private CalificacionDelivery existente(String estado) {
        CalificacionDelivery c = new CalificacionDelivery();
        c.setId(1);
        c.setIdRepartidor(8L);
        c.setEnvioId(9L);
        c.setEstrellas(5);
        c.setComentarioAnonimo("Texto");
        c.setEstadoModeracion(estado);
        return c;
    }

    @Test
    void conComentarioQuedaPendienteDeRevision() {
        prepararCreacion();
        CalificacionDeliveryResponseDTO dto = service.crear(new CalificacionDeliveryRequestDTO(8L, 9L, 5, "Muy bien"));
        assertEquals("PENDIENTE", dto.getEstadoModeracion());
    }

    @Test
    void sinComentarioSePublicaDirecto() {
        prepararCreacion();
        CalificacionDeliveryResponseDTO dto = service.crear(new CalificacionDeliveryRequestDTO(8L, 9L, 5, null));
        assertEquals("APROBADA", dto.getEstadoModeracion());
    }

    @Test
    void comentarioEnBlancoSeTrataComoSinComentario() {
        prepararCreacion();
        CalificacionDeliveryResponseDTO dto = service.crear(new CalificacionDeliveryRequestDTO(8L, 9L, 4, "   "));
        assertEquals("APROBADA", dto.getEstadoModeracion());
        assertNull(dto.getComentarioAnonimo());
    }

    @Test
    void rechazaUnComentarioDemasiadoLargo() {
        String largo = "x".repeat(501);
        assertThrows(EnvioBadRequestException.class,
                () -> service.crear(new CalificacionDeliveryRequestDTO(8L, 9L, 5, largo)));
        verifyNoInteractions(repository);
    }

    @Test
    void elAdministradorApruebaYRechaza() {
        when(repository.findById(1)).thenReturn(Optional.of(existente("PENDIENTE")));
        when(repository.save(any(CalificacionDelivery.class))).thenAnswer(i -> i.getArgument(0));
        assertEquals("APROBADA", service.moderar(1, true).getEstadoModeracion());
        assertEquals("RECHAZADA", service.moderar(1, false).getEstadoModeracion());
    }

    @Test
    void laColaDeModeracionRechazaUnEstadoInvalido() {
        assertThrows(EnvioBadRequestException.class, () -> service.listarPorEstado("BORRADA"));
        verifyNoInteractions(repository);
    }

    @Test
    void elListadoPublicoDelRepartidorSoloPideLasAprobadas() {
        when(repository.findByIdRepartidorAndEstadoModeracion(8L, CalificacionDelivery.APROBADA)).thenReturn(List.of());
        assertTrue(service.listarPorRepartidor(8L).isEmpty());
        verify(repository).findByIdRepartidorAndEstadoModeracion(8L, CalificacionDelivery.APROBADA);
        verify(repository, never()).findByIdRepartidor(any());
    }

    @Test
    void editarElComentarioVuelveAPendiente() {
        when(repository.findById(1)).thenReturn(Optional.of(existente("APROBADA")));
        when(repository.save(any(CalificacionDelivery.class))).thenAnswer(i -> i.getArgument(0));
        CalificacionDeliveryResponseDTO dto = service.actualizar(1, new CalificacionDeliveryRequestDTO(8L, 9L, 4, "Texto nuevo"));
        assertEquals("PENDIENTE", dto.getEstadoModeracion());
    }
}