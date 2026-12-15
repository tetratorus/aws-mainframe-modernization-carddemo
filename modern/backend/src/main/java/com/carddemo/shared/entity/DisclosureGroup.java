package com.carddemo.shared.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "disclosure_groups")
public class DisclosureGroup {

    @EmbeddedId
    private DisclosureGroupId id;

    @Column(name = "int_rate", precision = 6, scale = 2, nullable = false)
    private BigDecimal intRate = BigDecimal.ZERO;

    public DisclosureGroup() {
    }

    public DisclosureGroup(DisclosureGroupId id, BigDecimal intRate) {
        this.id = id;
        this.intRate = intRate;
    }

    public DisclosureGroupId getId() {
        return id;
    }

    public void setId(DisclosureGroupId id) {
        this.id = id;
    }

    public BigDecimal getIntRate() {
        return intRate;
    }

    public void setIntRate(BigDecimal intRate) {
        this.intRate = intRate;
    }
}
