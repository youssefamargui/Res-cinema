package com.cineresa.films.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "seat_operations", uniqueConstraints = @UniqueConstraint(
        name = "uk_seat_operation_projection_operation",
        columnNames = {"projection_id", "operation_id"}))
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SeatOperation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "projection_id", nullable = false)
    private Long projectionId;

    @Column(name = "operation_id", nullable = false, length = 100)
    private String operationId;

    @Column(name = "reservation_reference", nullable = false, length = 50)
    private String reservationReference;

    @Column(name = "operation_type", nullable = false, length = 10)
    private String operationType;

    @Column(name = "seat_count", nullable = false)
    private int seatCount;
}
