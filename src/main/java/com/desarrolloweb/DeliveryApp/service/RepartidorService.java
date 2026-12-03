package com.desarrolloweb.DeliveryApp.service;

import com.desarrolloweb.DeliveryApp.dto.repartidor.DisponibilidadRequestDTO;
import com.desarrolloweb.DeliveryApp.dto.envio.EnvioResponseDTO;
import com.desarrolloweb.DeliveryApp.dto.envio.EnvioResponseMapper;
import com.desarrolloweb.DeliveryApp.entity.Envio;
import com.desarrolloweb.DeliveryApp.entity.EstadoEnvio;
import com.desarrolloweb.DeliveryApp.repository.EnvioRepository;
import com.desarrolloweb.DeliveryApp.dto.repartidor.RepartidorCreateRequestDTO;
import com.desarrolloweb.DeliveryApp.dto.repartidor.RepartidorResponseDTO;
import com.desarrolloweb.DeliveryApp.dto.repartidor.RepartidorUpdateRequestDTO;
import com.desarrolloweb.DeliveryApp.dto.repartidor.VehiculoActivoRequestDTO;
import com.desarrolloweb.DeliveryApp.entity.Repartidor;
import com.desarrolloweb.DeliveryApp.repository.RepartidorRepository;
import com.desarrolloweb.DeliveryApp.repository.UsuarioRepository;
import com.desarrolloweb.DeliveryApp.repository.VehiculoRepository;
import com.desarrolloweb.DeliveryApp.exception.EnvioConflictException;
import com.desarrolloweb.DeliveryApp.exception.NotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RepartidorService {
    private static final Set<EstadoEnvio> ESTADOS_ACTIVOS = Set.of(
            EstadoEnvio.REPARTIDOR_ASIGNADO,
            EstadoEnvio.EN_ORIGEN,
            EstadoEnvio.EN_CAMINO, EstadoEnvio.INCIDENCIA);


    private final RepartidorRepository repartidorRepository;
    private final UsuarioRepository usuarioRepository;
    private final EnvioRepository envioRepository;
    private final VehiculoRepository vehiculoRepository;
    @org.springframework.beans.factory.annotation.Autowired
    private RepartidorPresenciaService presencia;

    public RepartidorService(RepartidorRepository repartidorRepository,
                             UsuarioRepository usuarioRepository,
                             EnvioRepository envioRepository,
                             VehiculoRepository vehiculoRepository) {
        this.repartidorRepository = repartidorRepository;
        this.usuarioRepository = usuarioRepository;
        this.envioRepository = envioRepository;
        this.vehiculoRepository = vehiculoRepository;
    }

    // "disponible" es la voluntad de recibir trabajos (0/1), no el estado de ocupacion.
    // La ocupacion se calcula desde los envios activos, sin modificar PostgreSQL.
    private RepartidorResponseDTO mapearRepartidor(Repartidor repartidor) {
        boolean ocupado = envioRepository.existsByRepartidorIdAndEstadoIn(
                repartidor.getIdRepartidor(), ESTADOS_ACTIVOS);
        boolean puedeRecibirEnvios = presencia != null && presencia.activo(repartidor.getIdRepartidor())
                && !repartidor.isSuspendido() && !ocupado && repartidor.getVehiculoActId() != null;

        RepartidorResponseDTO respuesta = new RepartidorResponseDTO(
                repartidor.getIdRepartidor(),
                repartidor.getFotoUrl(),
                puedeRecibirEnvios ? 1 : 0,
                repartidor.getSaldoAcumulado(),
                repartidor.getCalificacionPromedio(),
                repartidor.getTasaRechazoInterna(),
                repartidor.getVehiculoActId());
        respuesta.setSuspendido(repartidor.isSuspendido());
        respuesta.setMotivoSuspension(repartidor.getMotivoSuspension());
        respuesta.setFechaSuspension(repartidor.getFechaSuspension());
        respuesta.setOcupado(ocupado);
        respuesta.setPuedeRecibirEnvios(puedeRecibirEnvios);
        return respuesta;
    }

    // Registrar nuevo repartidor (Método POST)
    public RepartidorResponseDTO registrarRepartidor(RepartidorCreateRequestDTO createDTO) {
        if (createDTO == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Datos del repartidor obligatorios");
        }
        // El ID del repartidor es el mismo ID de un usuario existente.
        if (createDTO.getUsuarioId() == null || createDTO.getUsuarioId() < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Se requiere usuarioId");
        }
        if (!usuarioRepository.existsById(createDTO.getUsuarioId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "El usuario no existe");
        }
        if (repartidorRepository.existsById(createDTO.getUsuarioId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ese usuario ya es repartidor");
        }
        validarVehiculoExistente(createDTO.getVehiculoActId());
        Repartidor repartidor = new Repartidor();
        repartidor.setIdRepartidor(createDTO.getUsuarioId());
        repartidor.setFotoUrl(createDTO.getFotoUrl());
        repartidor.setVehiculoActId(createDTO.getVehiculoActId());

        // Asignar valores por defecto según el requerimiento
        repartidor.setDisponible(0);
        repartidor.setSaldoAcumulado(BigDecimal.ZERO);
        repartidor.setCalificacionPromedio(BigDecimal.ZERO);
        repartidor.setTasaRechazoInterna(0);

        // Guardar usando el ID del usuario (no es autogenerado en la tabla repartidor)
        Repartidor repartidorGuardado = repartidorRepository.save(repartidor);

        // Devolver la respuesta mapeada
        return mapearRepartidor(repartidorGuardado);
    }

    // Listar todos los repartidores (Método GET)
    public List<RepartidorResponseDTO> listarRepartidores() {
        return repartidorRepository.findAll().stream()
                .map(repartidor -> mapearRepartidor(repartidor))
                .toList();
    }

    // Obtener perfil por ID (Método GET)
    public RepartidorResponseDTO obtenerPorId(Long idRepartidor) {
        Repartidor repartidor = repartidorRepository.findById(idRepartidor)
                .orElseThrow(() -> new NotFoundException("No se encontró un perfil de repartidor asociado al ID: " + idRepartidor));

        return mapearRepartidor(repartidor);
    }

    // Actualizar datos de un repartidor (Método PUT)
    @Transactional
    public RepartidorResponseDTO actualizarRepartidor(Long idRepartidor, RepartidorUpdateRequestDTO updateDTO) {
        if (updateDTO == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Datos obligatorios");
        }
        Repartidor repartidor = repartidorRepository.buscarParaAsignar(idRepartidor)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Repartidor no encontrado"));
        // La disponibilidad la calcula el sistema; PUT no puede activarla.
        if (!Objects.equals(repartidor.getVehiculoActId(), updateDTO.getVehiculoActId())) {
            impedirCambioVehiculoEnCurso(idRepartidor);
            validarVehiculoExistente(updateDTO.getVehiculoActId());
        }
        repartidor.setFotoUrl(updateDTO.getFotoUrl());

        repartidor.setVehiculoActId(updateDTO.getVehiculoActId());

        Repartidor repartidorActualizado = repartidorRepository.save(repartidor);

        return mapearRepartidor(repartidorActualizado);
    }

    // Eliminar repartidor (Método DELETE)
    public void eliminarRepartidor(Long idRepartidor) {
        if (!repartidorRepository.existsByIdRepartidor(idRepartidor)) {
            throw new NotFoundException("No se puede eliminar. El repartidor con ID: " + idRepartidor + " no existe.");
        }
        if (envioRepository.existsByRepartidorId(idRepartidor)) {
            throw new EnvioConflictException("No se puede eliminar un repartidor con envios asociados");
        }
        repartidorRepository.deleteById(idRepartidor);
    }
    
    /** ADMIN: suspende sin borrar envíos ni quitar el rol CLIENTE. */
    @Transactional
    public RepartidorResponseDTO suspender(Long id, String motivo) {
        if (motivo == null || motivo.isBlank() || motivo.trim().length() > 500) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Motivo obligatorio (maximo 500 caracteres)");
        }
        Repartidor r = repartidorRepository.buscarParaAsignar(id)
                .orElseThrow(() -> new NotFoundException("Repartidor no encontrado"));
        if (!"APROBADA".equalsIgnoreCase(r.getEstadoSolicitud())) {
            throw new EnvioConflictException("Solo se puede suspender a un repartidor aprobado");
        }
        if (r.isSuspendido()) {
            throw new EnvioConflictException("El repartidor ya esta suspendido");
        }
        impedirCambioVehiculoEnCurso(id);
        r.setSuspendido(true);
        r.setDisponible(0);
        r.setMotivoSuspension(motivo.trim());
        r.setFechaSuspension(LocalDateTime.now());
        Repartidor guardado = repartidorRepository.save(r);
        if (presencia != null) presencia.salir(id);
        return mapearRepartidor(guardado);
    }

    /** ADMIN: revierte la suspension; no habilita la presencia automaticamente. */
    @Transactional
    public RepartidorResponseDTO rehabilitar(Long id) {
        Repartidor r = repartidorRepository.buscarParaAsignar(id)
                .orElseThrow(() -> new NotFoundException("Repartidor no encontrado"));
        if (!r.isSuspendido()) {
            throw new EnvioConflictException("El repartidor no esta suspendido");
        }
        if (!"APROBADA".equalsIgnoreCase(r.getEstadoSolicitud())) {
            throw new EnvioConflictException("La cuenta no tiene el alta aprobada");
        }
        r.setSuspendido(false);
        // Se conserva el último motivo y fecha como antecedente administrativo.
        return mapearRepartidor(repartidorRepository.save(r));
    }

    // Endpoint antiguo: no se permite activar manualmente la disponibilidad.
    public RepartidorResponseDTO actualizarDisponibilidad(Long idRepartidor, DisponibilidadRequestDTO dto) {
        throw new ResponseStatusException(HttpStatus.CONFLICT,
                "La disponibilidad es automatica: ingresá al panel de repartidor");
    }

    @Transactional(readOnly = true)
    public RepartidorResponseDTO registrarPresencia(Long idRepartidor) {
        Repartidor perfil = repartidorRepository.findById(idRepartidor)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Perfil no encontrado"));
        boolean habilitado = usuarioRepository.findById(idRepartidor)
                .map(u -> u.getRoles().stream().anyMatch(r -> "REPARTIDOR".equalsIgnoreCase(r.getNombre())))
                .orElse(false);
        if (!habilitado) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Pendiente de aprobacion");
        if (perfil.isSuspendido()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Repartidor suspendido por administracion");
        if (presencia == null) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        presencia.registrar(idRepartidor);
        return mapearRepartidor(perfil);
    }
    public void salirDelModoRepartidor(Long idRepartidor) {
        if (presencia != null) presencia.salir(idRepartidor);
    }

    /** CLIENTE solicita un perfil pendiente de aprobacion; no se otorga ROLE_REPARTIDOR. */
    @Transactional
    public RepartidorResponseDTO solicitarAlta(Long usuarioId) {
        if (repartidorRepository.existsById(usuarioId))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya existe una solicitud o perfil");
        RepartidorCreateRequestDTO dto = new RepartidorCreateRequestDTO();
        dto.setUsuarioId(usuarioId);
        return registrarRepartidor(dto);
    }

    // Cambiar vehículo activo (Método PATCH)
    @Transactional
    public RepartidorResponseDTO actualizarVehiculoActivo(Long idRepartidor, VehiculoActivoRequestDTO vehiculoActivoDTO) {
        if (vehiculoActivoDTO == null || vehiculoActivoDTO.getVehiculoActId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Se requiere vehiculoActId");
        }
        Repartidor repartidor = repartidorRepository.buscarParaAsignar(idRepartidor)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Repartidor no encontrado"));
        if (!Objects.equals(repartidor.getVehiculoActId(), vehiculoActivoDTO.getVehiculoActId())) {
            impedirCambioVehiculoEnCurso(idRepartidor);
            validarVehiculoExistente(vehiculoActivoDTO.getVehiculoActId());
        }
        repartidor.setVehiculoActId(vehiculoActivoDTO.getVehiculoActId());
        Repartidor actualizado = repartidorRepository.save(repartidor);

        return mapearRepartidor(actualizado);
    }

    private void impedirCambioVehiculoEnCurso(Long idRepartidor) {
        if (envioRepository.existsByRepartidorIdAndEstadoIn(idRepartidor,
                Set.of(EstadoEnvio.REPARTIDOR_ASIGNADO, EstadoEnvio.EN_ORIGEN, EstadoEnvio.EN_CAMINO, EstadoEnvio.INCIDENCIA))) {
            throw new EnvioConflictException("No se puede cambiar el vehiculo durante un envio activo");
        }
    }

    private void validarVehiculoExistente(Long vehiculoId) {
        if (vehiculoId != null && (vehiculoId < 1 || !vehiculoRepository.existsById(vehiculoId))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Vehiculo activo no encontrado");
        }
    }

    private void validarDisponibilidad(Long idRepartidor, int disponible) {
        if (disponible != 0 && disponible != 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Disponible debe ser 0 o 1");
        }
        if (disponible == 1 && envioRepository.existsByRepartidorIdAndEstadoIn(idRepartidor,
                List.of(EstadoEnvio.REPARTIDOR_ASIGNADO, EstadoEnvio.EN_ORIGEN, EstadoEnvio.EN_CAMINO, EstadoEnvio.INCIDENCIA))) {
            throw new EnvioConflictException("No puede marcarse disponible con un envio activo");
        }
    }

    // Historial completo (sin cambiar el endpoint que ya usa Postman).
    // El estado es opcional: /historial-pedidos?estado=ENTREGADO
    @Transactional(readOnly = true)
    public List<EnvioResponseDTO> obtenerHistorialPedidos(Long idRepartidor, EstadoEnvio estado) {
        if (!repartidorRepository.existsByIdRepartidor(idRepartidor)) {
            throw new NotFoundException("No se encontró el repartidor con ID: " + idRepartidor);
        }

        List<Envio> envios = estado == null
                ? envioRepository.findByRepartidorIdOrderByIdEnvioDesc(idRepartidor)
                : envioRepository.findByRepartidorIdAndEstadoOrderByIdEnvioDesc(idRepartidor, estado);

        return envios.stream().map(envio -> EnvioResponseMapper.mapear(envio, null)).toList();
    }

    // Solo entregas activas. No incluye entregados ni cancelados.
    @Transactional(readOnly = true)
    public List<EnvioResponseDTO> obtenerEnviosActivos(Long idRepartidor) {
        if (!repartidorRepository.existsByIdRepartidor(idRepartidor)) {
            throw new NotFoundException("No se encontró el repartidor con ID: " + idRepartidor);
        }
        return envioRepository.findByRepartidorIdAndEstadoInOrderByIdEnvioDesc(
                idRepartidor, ESTADOS_ACTIVOS).stream()
                .map(envio -> EnvioResponseMapper.mapear(envio, null))
                .toList();
    }

    // Obtener balance del repartidor (Método GET)
    public BigDecimal obtenerBalance(Long idRepartidor) {
        Repartidor repartidor = repartidorRepository.findById(idRepartidor)
                .orElseThrow(() -> new NotFoundException("No se encontró el repartidor con ID: " + idRepartidor));

        return repartidor.getSaldoAcumulado();
    }
}
