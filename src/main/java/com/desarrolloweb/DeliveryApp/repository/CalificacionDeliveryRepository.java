package com.desarrolloweb.DeliveryApp.repository;

import com.desarrolloweb.DeliveryApp.entity.CalificacionDelivery;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CalificacionDeliveryRepository extends JpaRepository<CalificacionDelivery, Integer> {

    List<CalificacionDelivery> findByIdRepartidor(Long idRepartidor);

    /** Solo las calificaciones con el estado de moderacion pedido (por ejemplo APROBADA). */
    List<CalificacionDelivery> findByIdRepartidorAndEstadoModeracion(Long idRepartidor, String estadoModeracion);

    /** Cola de moderacion: las mas nuevas primero. */
    List<CalificacionDelivery> findByEstadoModeracionOrderByIdDesc(String estadoModeracion);

    Optional<CalificacionDelivery> findByEnvioId(Long envioId);

    boolean existsByEnvioId(Long envioId);

    long countByIdRepartidor(Long idRepartidor);

    long countByIdRepartidorAndEstadoModeracion(Long idRepartidor, String estadoModeracion);

    /** El promedio solo cuenta las calificaciones aprobadas. */
    @Query("SELECT AVG(c.estrellas) FROM CalificacionDelivery c WHERE c.idRepartidor = :idRepartidor AND c.estadoModeracion = 'APROBADA'")
    Double promedioPorRepartidor(@Param("idRepartidor") Long idRepartidor);
}