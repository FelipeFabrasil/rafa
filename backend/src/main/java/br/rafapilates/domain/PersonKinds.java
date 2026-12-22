package br.rafapilates.domain;

public final class PersonKinds {
  public static final String PACIENTE = "paciente";
  public static final String ALUNO = "aluno";

  private PersonKinds() {}

  public static boolean isKnown(String kind) {
    return PACIENTE.equals(kind) || ALUNO.equals(kind);
  }

  public static boolean isPaciente(String kind) {
    return PACIENTE.equals(kind);
  }

  public static boolean isAluno(String kind) {
    return ALUNO.equals(kind);
  }

  public static String label(String kind) {
    if (isPaciente(kind)) return "Paciente";
    if (isAluno(kind)) return "Aluno";
    return "Sem tipo";
  }

  public static String noun(String kind) {
    if (isPaciente(kind)) return "paciente";
    if (isAluno(kind)) return "aluno";
    return "cadastro";
  }

  public static String missingPhoneError(String kind) {
    if (isAluno(kind)) return "Aluno sem telefone válido para WhatsApp.";
    if (isPaciente(kind)) return "Paciente sem telefone válido para WhatsApp.";
    return "Cadastro sem telefone válido para WhatsApp.";
  }
}
