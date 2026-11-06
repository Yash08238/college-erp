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

/** Ordered term of a course; {@code number} is unique per course. */
@Entity
@Table(name = "semesters")
@Getter
@Setter
@NoArgsConstructor
public class Semester extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    @Column(name = "number", nullable = false)
    private int number;

    @Column(name = "name", nullable = false, length = 64)
    private String name;

    @Column(name = "active", nullable = false)
    private boolean active = true;
}
