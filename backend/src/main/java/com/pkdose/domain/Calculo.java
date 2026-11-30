package com.pkdose.domain;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "calculo")
public class Calculo {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "drug_id")
    private Drug drug;

    @Column(name = "criado_em", insertable = false, updatable = false)
    private OffsetDateTime criadoEm;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> entrada;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> saida;

    @Column(name = "versao_modelo", nullable = false)
    private String versaoModelo;

    public Integer getId() { return id; }
    public Drug getDrug() { return drug; }
    public void setDrug(Drug d) { this.drug = d; }
    public OffsetDateTime getCriadoEm() { return criadoEm; }
    public Map<String, Object> getEntrada() { return entrada; }
    public void setEntrada(Map<String, Object> e) { this.entrada = e; }
    public Map<String, Object> getSaida() { return saida; }
    public void setSaida(Map<String, Object> s) { this.saida = s; }
    public String getVersaoModelo() { return versaoModelo; }
    public void setVersaoModelo(String v) { this.versaoModelo = v; }
}
