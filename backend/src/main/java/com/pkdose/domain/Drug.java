package com.pkdose.domain;

import jakarta.persistence.*;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "drug")
public class Drug {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, unique = true)
    private String nome;

    @Column(name = "nome_normalizado", nullable = false, unique = true)
    private String nomeNormalizado;

    @Column(nullable = false)
    private String via = "oral";

    @Column(name = "f") private Double f;
    @Column(name = "v_ref") private Double vRef;
    @Column(name = "peso_ref") private Double pesoRef = 70.0;
    @Column(name = "cl_ref") private Double clRef;
    @Column(name = "fe") private Double fe;
    @Column(name = "tfg_ref") private Double tfgRef;
    @Column(name = "ka") private Double ka;
    @Column(name = "ka_metodo") private String kaMetodo;
    @Column(name = "c_eficaz") private Double cEficaz;
    @Column(name = "c_toxica") private Double cToxica;

    @Column(nullable = false)
    private boolean completo;

    private String origem;

    @OneToMany(mappedBy = "drug", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<DrugParamSource> fontes = new ArrayList<>();

    public Integer getId() { return id; }
    public String getNome() { return nome; }
    public void setNome(String nome) { this.nome = nome; }
    public String getNomeNormalizado() { return nomeNormalizado; }
    public void setNomeNormalizado(String n) { this.nomeNormalizado = n; }
    public String getVia() { return via; }
    public void setVia(String via) { this.via = via; }
    public Double getF() { return f; }
    public void setF(Double f) { this.f = f; }
    public Double getVRef() { return vRef; }
    public void setVRef(Double v) { this.vRef = v; }
    public Double getPesoRef() { return pesoRef; }
    public void setPesoRef(Double p) { this.pesoRef = p; }
    public Double getClRef() { return clRef; }
    public void setClRef(Double c) { this.clRef = c; }
    public Double getFe() { return fe; }
    public void setFe(Double fe) { this.fe = fe; }
    public Double getTfgRef() { return tfgRef; }
    public void setTfgRef(Double t) { this.tfgRef = t; }
    public Double getKa() { return ka; }
    public void setKa(Double ka) { this.ka = ka; }
    public String getKaMetodo() { return kaMetodo; }
    public void setKaMetodo(String m) { this.kaMetodo = m; }
    public Double getCEficaz() { return cEficaz; }
    public void setCEficaz(Double c) { this.cEficaz = c; }
    public Double getCToxica() { return cToxica; }
    public void setCToxica(Double c) { this.cToxica = c; }
    public boolean isCompleto() { return completo; }
    public void setCompleto(boolean c) { this.completo = c; }
    public String getOrigem() { return origem; }
    public void setOrigem(String o) { this.origem = o; }
    public List<DrugParamSource> getFontes() { return fontes; }

    public void addFonte(DrugParamSource s) {
        s.setDrug(this);
        fontes.add(s);
    }
}
