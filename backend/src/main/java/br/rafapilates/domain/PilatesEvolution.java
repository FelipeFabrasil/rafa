package br.rafapilates.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "pilates_evolutions")
public class PilatesEvolution {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false)
  private Long patientId;

  @Column(nullable = false)
  private String sessionDate;

  @Column(nullable = false, length = 500)
  private String entrada = "";

  @Column(length = 4000)
  private String saida;

  @Column(nullable = false)
  private String therapistSignature;

  @Column(nullable = false)
  private String createdAt;

  public Long getId() {
    return id;
  }

  public Long getPatientId() {
    return patientId;
  }

  public void setPatientId(Long patientId) {
    this.patientId = patientId;
  }

  public String getSessionDate() {
    return sessionDate;
  }

  public void setSessionDate(String sessionDate) {
    this.sessionDate = sessionDate;
  }

  public String getEntrada() {
    return entrada;
  }

  public void setEntrada(String entrada) {
    this.entrada = entrada;
  }

  public String getSaida() {
    return saida;
  }

  public void setSaida(String saida) {
    this.saida = saida;
  }

  public String getTherapistSignature() {
    return therapistSignature;
  }

  public void setTherapistSignature(String therapistSignature) {
    this.therapistSignature = therapistSignature;
  }

  public String getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(String createdAt) {
    this.createdAt = createdAt;
  }
}
