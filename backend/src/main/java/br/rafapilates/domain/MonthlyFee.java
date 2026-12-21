package br.rafapilates.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
    name = "monthly_fees",
    uniqueConstraints = @UniqueConstraint(columnNames = {"patient_id", "competence"}))
public class MonthlyFee {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false)
  private Long patientId;

  @Column(nullable = false)
  private String competence;

  @Column(nullable = false)
  private int amountCents;

  @Column(nullable = false)
  private String dueDate;

  @Column(nullable = false)
  private String status = "pendente";

  private String paidAt;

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

  public String getCompetence() {
    return competence;
  }

  public void setCompetence(String competence) {
    this.competence = competence;
  }

  public int getAmountCents() {
    return amountCents;
  }

  public void setAmountCents(int amountCents) {
    this.amountCents = amountCents;
  }

  public String getDueDate() {
    return dueDate;
  }

  public void setDueDate(String dueDate) {
    this.dueDate = dueDate;
  }

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
  }

  public String getPaidAt() {
    return paidAt;
  }

  public void setPaidAt(String paidAt) {
    this.paidAt = paidAt;
  }

  public String getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(String createdAt) {
    this.createdAt = createdAt;
  }
}
