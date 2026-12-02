package com.desarrolloweb.DeliveryApp.service;

import com.desarrolloweb.DeliveryApp.dto.calificacionDelivery.CalificacionDeliveryRequestDTO;
import com.desarrolloweb.DeliveryApp.dto.calificacionDelivery.CalificacionDeliveryResponseDTO;
import com.desarrolloweb.DeliveryApp.entity.CalificacionDelivery;
import com.desarrolloweb.DeliveryApp.repository.CalificacionDeliveryRepository;
import com.desarrolloweb.DeliveryApp.exception.NotFoundException;
import com.desarrolloweb.DeliveryApp.exception.EnvioBadRequestException;
import com.desarrolloweb.DeliveryApp.exception.EnvioConflictException;
import com.desarrolloweb.DeliveryApp.repository.EnvioRepository;
import com.desarrolloweb.DeliveryApp.repository.RepartidorRepository;
import com.desarrolloweb.DeliveryApp.entity.Envio;
import com.desarrolloweb.DeliveryApp.entity.EstadoEnvio;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

@Service
public class CalificacionDeliveryService {

    private static final int MAX_COMENTARIO = 500;
    private static final Set<String> ESTADOS = Set.of(
            CalificacionDelivery.PENDIENTE, CalificacionDelivery.APROBADA, CalificacionDelivery.RECHAZADA);

    private final CalificacionDeliveryRepository repository;
    private final EnvioRepository envioRepository;
    private final RepartidorRepository repartidorRepository;

    public CalificacionDeliveryService(CalificacionDeliveryRepository repository,
                                       EnvioRepository envioRepository,
                                       RepartidorRepository repartidorRepository) {
        this.repository = repository;
        this.envioRepository = envioRepository;
        this.repartidorRepository = repartidorRepository;
    }

    @Transactional
    public CalificacionDeliveryResponseDTO crear(CalificacionDeliveryRequestDTO r) {
        if (r == null || r.getRepartidorId() == null || r.getEnvioId() == null) {
            throw new EnvioBadRequestException("Repartidor y envio son obligatorios");
        }
        validarEstrellas(r.getEstrellas());
        String comentario = limpiarComentario(r.getComentarioAnonimo());
        Envio envio = envioRepository.findById(r.getEnvioId())
                .orElseThrow(() -> new NotFoundException("Envio no encontrado"));
        if (!repartidorRepository.existsById(r.getRepartidorId())) {
            throw new NotFoundException("Repartidor no encontrado");
        }
        if (envio.getEstado() != EstadoEnvio.ENTREGADO) {
            throw new EnvioConflictException("Solo pueden calificarse envios entregados");
        }
        if (!r.getRepartidorId().equals(envio.getRepartidorId())) {
            throw new EnvioConflictException("El repartidor no corresponde al envio");
        }
        if (repository.existsByEnvioId(r.getEnvioId())) {
            throw new EnvioConflictException("El envio ya fue calificado");
        }
        CalificacionDelivery c = new CalificacionDelivery();
        c.setIdRepartidor(r.getRepartidorId());
        c.setEnvioId(r.getEnvioId());
        c.setEstrellas(r.getEstrellas());
        c.setComentarioAnonimo(comentario);
        c.setEstadoModeracion(estadoInicial(comentario));
        return aDto(repository.save(c));
    }

    public CalificacionDeliveryResponseDTO buscarPorId(Integer id) {
        return aDto(repository.findById(id)
                .orElseThrow(() -> new NotFoundException("Calificación no encontrada con id " + id)));
    }

    public CalificacionDeliveryResponseDTO buscarPorEnvio(Long envioId) {
        return aDto(repository.findByEnvioId(envioId)
                .orElseThrow(() -> new NotFoundException("El envío " + envioId + " no tiene calificación")));
    }

    /** Publico: solo las calificaciones aprobadas. */
    public List<CalificacionDeliveryResponseDTO> listarPorRepartidor(Long repartidorId) {
        return repository.findByIdRepartidorAndEstadoModeracion(repartidorId, CalificacionDelivery.APROBADA)
                .stream().map(this::aDto).toList();
    }

    public Double promedioPorRepartidor(Long repartidorId) {
        Double prom = repository.promedioPorRepartidor(repartidorId);
        return prom == null ? 0.0 : Math.round(prom * 100.0) / 100.0;
    }

    public long contarPorRepartidor(Long repartidorId) {
        return repository.countByIdRepartidorAndEstadoModeracion(repartidorId, CalificacionDelivery.APROBADA);
    }

    /** Administracion: cola de moderacion por estado (por ejemplo PENDIENTE). */
    public List<CalificacionDeliveryResponseDTO> listarPorEstado(String estado) {
        String e = estado == null ? CalificacionDelivery.PENDIENTE : estado.trim().toUpperCase(java.util.Locale.ROOT);
        if (!ESTADOS.contains(e)) {
            throw new EnvioBadRequestException("Estado invalido: use PENDIENTE, APROBADA o RECHAZADA");
        }
        return repository.findByEstadoModeracionOrderByIdDesc(e).stream().map(this::aDto).toList();
    }

    /** Administracion: aprueba (se publica) o rechaza (no se publica ni cuenta en el promedio). */
    @Transactional
    public CalificacionDeliveryResponseDTO moderar(Integer id, boolean aprobar) {
        CalificacionDelivery c = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("Calificación no encontrada con id " + id));
        c.setEstadoModeracion(aprobar ? CalificacionDelivery.APROBADA : CalificacionDelivery.RECHAZADA);
        return aDto(repository.save(c));
    }

    @Transactional
    public CalificacionDeliveryResponseDTO actualizar(Integer id, CalificacionDeliveryRequestDTO r) {
        if (r == null) throw new EnvioBadRequestException("Datos de calificacion obligatorios");
        CalificacionDelivery c = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("Calificación no encontrada con id " + id));
        validarEstrellas(r.getEstrellas());
        String comentario = limpiarComentario(r.getComentarioAnonimo());
        c.setEstrellas(r.getEstrellas());
        c.setComentarioAnonimo(comentario);
        // Un comentario nuevo o editado vuelve a revision; sin comentario no hay nada que moderar.
        c.setEstadoModeracion(estadoInicial(comentario));
        return aDto(repository.save(c));
    }

    public void eliminar(Integer id) {
        if (!repository.existsById(id)) {
            throw new NotFoundException("Calificación no encontrada con id " + id);
        }
        repository.deleteById(id);
    }

    private void validarEstrellas(Integer e) {
        if (e == null || e < 1 || e > 5) {
            throw new EnvioBadRequestException("Las estrellas deben estar entre 1 y 5");
        }
    }

    /** Quita espacios; un comentario vacio se guarda como null. */
    private String limpiarComentario(String comentario) {
        if (comentario == null || comentario.trim().isEmpty()) return null;
        String limpio = comentario.trim();
        if (limpio.length() > MAX_COMENTARIO) {
            throw new EnvioBadRequestException("El comentario no puede superar los " + MAX_COMENTARIO + " caracteres");
        }
        return limpio;
    }

    private String estadoInicial(String comentarioLimpio) {
        return comentarioLimpio == null ? CalificacionDelivery.APROBADA : CalificacionDelivery.PENDIENTE;
    }

    private CalificacionDeliveryResponseDTO aDto(CalificacionDelivery c) {
        return new CalificacionDeliveryResponseDTO(c.getId(), c.getIdRepartidor(), c.getEnvioId(),
                c.getEstrellas(), c.getComentarioAnonimo(), c.getEstadoModeracion());
    }
}