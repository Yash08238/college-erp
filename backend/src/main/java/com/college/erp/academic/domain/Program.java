package com.college.erp.academic.domain;

import com.college.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Degree programme offered by a department. {@code degreeLevel} is one of UG, PG, DIPLOMA, CERTIFICATE. */
@Entity
@Table(name = "programs")
@Getter
@Setter
@NoArgsConstructor
public class Program extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "department_id", nullable = false)
    private Department department;

    @Column(name = "code", nullable = false, length = 16)
    private String code;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "degree_level", nullable = false, length = 16)
    private String degreeLevel;

    @Column(name = "duration_years", nullable = false)
    private int durationYears;

    @Column(name = "active", nullable = false)
    private boolean active = true;
}
