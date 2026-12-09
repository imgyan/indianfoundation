package com.attendance.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "salary_components")
public class SalaryComponent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "salary_revision_id", nullable = false)
    private SalaryRevision salaryRevision;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "component_type", nullable = false, length = 20)
    private SalaryComponentType componentType;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    public Long getId() { return id; }

    public SalaryRevision getSalaryRevision() { return salaryRevision; }
    public void setSalaryRevision(SalaryRevision salaryRevision) {
        this.salaryRevision = salaryRevision;
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public SalaryComponentType getComponentType() { return componentType; }
    public void setComponentType(SalaryComponentType componentType) {
        this.componentType = componentType;
    }

    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
}
