package com.desarrolloweb.DeliveryApp.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "calificacion_delivery")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CalificacionDelivery {

    /** Estados de moderacion: solo las APROBADAS se muestran y cuentan en el promedio. */
    public static final String PENDIENTE = "PENDIENTE";
    public static final String APROBADA = "APROBADA";
    public static final String RECHAZADA = "RECHAZADA";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_calificacion")
    private Integer id;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.INTEGER)
    @Column(name = "id_repartidor", nullable = false)
    private Long idRepartidor;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.INTEGER)
    @Column(name = "envio_id", nullable = false)
    private Long envioId;

    @Column(nullable = false)
    private Integer estrellas;

    @Column(name = "comentario_anonimo", columnDefinition = "TEXT")
    private String comentarioAnonimo;

    @Column(name = "estado_moderacion", nullable = false, length = 20)
    private String estadoModeracion = APROBADA;
}