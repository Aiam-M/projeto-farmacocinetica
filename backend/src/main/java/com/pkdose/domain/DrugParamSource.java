package com.pkdose.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "drug_param_source")
public class DrugParamSource {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "drug_id")
    private Drug drug;

    @Column(nullable = false)
    private String parametro;
    private Double valor;
    private String unidade;
    private String populacao;
    @Column(name = "fonte_doi") private String fonteDoi;
    private String metodo;

    public Integer getId() { return id; }
    public Drug getDrug() { return drug; }
    public void setDrug(Drug d) { this.drug = d; }
    public String getParametro() { return parametro; }
    public void setParametro(String p) { this.parametro = p; }
    public Double getValor() { return valor; }
    public void setValor(Double v) { this.valor = v; }
    public String getUnidade() { return unidade; }
    public void setUnidade(String u) { this.unidade = u; }
    public String getPopulacao() { return populacao; }
    public void setPopulacao(String p) { this.populacao = p; }
    public String getFonteDoi() { return fonteDoi; }
    public void setFonteDoi(String f) { this.fonteDoi = f; }
    public String getMetodo() { return metodo; }
    public void setMetodo(String m) { this.metodo = m; }
}
