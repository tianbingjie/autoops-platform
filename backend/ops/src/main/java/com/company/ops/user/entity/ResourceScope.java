package com.company.ops.user.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "resource_scopes", uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "scope_type", "scope_value"}))
public class ResourceScope {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "user_id", nullable = false) private User user;
    @Enumerated(EnumType.STRING) @Column(name = "scope_type", nullable = false, length = 30) private ScopeType scopeType;
    @Column(name = "scope_value", nullable = false, length = 100) private String scopeValue;
    protected ResourceScope() {}
    public ResourceScope(User user, ScopeType scopeType, String scopeValue) { this.user=user; this.scopeType=scopeType; this.scopeValue=scopeValue; }
    public Long getId(){return id;} public ScopeType getScopeType(){return scopeType;} public String getScopeValue(){return scopeValue;}
}
