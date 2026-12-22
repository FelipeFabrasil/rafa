package br.rafapilates.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "rafa")
public class RafaProperties {
  private String studioName = "Studio Movimente";
  private String staffUser = "equipe";
  private String staffPassword = "rafa123";
  private String firstAccessCode = "";
  private String maintenanceUser = "";
  private String maintenancePassword = "";
  private String maintenanceName = "Manutenção";
  private String sessionSecret = "rafa-dev-session";
  private int reminderDays = 3;
  private boolean remindersEnabled = true;
  private boolean seedDemo = true;
  private String frontendOrigin = "http://localhost:5173";
  private Evolution evolution = new Evolution();

  public String getStudioName() {
    return studioName;
  }

  public void setStudioName(String studioName) {
    this.studioName = studioName;
  }

  public String getStaffUser() {
    return staffUser;
  }

  public void setStaffUser(String staffUser) {
    this.staffUser = staffUser;
  }

  public String getStaffPassword() {
    return staffPassword;
  }

  public void setStaffPassword(String staffPassword) {
    this.staffPassword = staffPassword;
  }

  public String getFirstAccessCode() {
    return firstAccessCode == null ? "" : firstAccessCode;
  }

  public void setFirstAccessCode(String firstAccessCode) {
    this.firstAccessCode = firstAccessCode;
  }

  public String getMaintenanceUser() {
    return maintenanceUser == null ? "" : maintenanceUser.trim();
  }

  public void setMaintenanceUser(String maintenanceUser) {
    this.maintenanceUser = maintenanceUser;
  }

  public String getMaintenancePassword() {
    return maintenancePassword == null ? "" : maintenancePassword;
  }

  public void setMaintenancePassword(String maintenancePassword) {
    this.maintenancePassword = maintenancePassword;
  }

  public String getMaintenanceName() {
    return maintenanceName == null || maintenanceName.isBlank() ? "Manutenção" : maintenanceName;
  }

  public void setMaintenanceName(String maintenanceName) {
    this.maintenanceName = maintenanceName;
  }

  public String getSessionSecret() {
    return sessionSecret;
  }

  public void setSessionSecret(String sessionSecret) {
    this.sessionSecret = sessionSecret;
  }

  public int getReminderDays() {
    return reminderDays < 0 ? 3 : reminderDays;
  }

  public void setReminderDays(int reminderDays) {
    this.reminderDays = reminderDays;
  }

  public boolean isRemindersEnabled() {
    return remindersEnabled;
  }

  public void setRemindersEnabled(boolean remindersEnabled) {
    this.remindersEnabled = remindersEnabled;
  }

  public boolean isSeedDemo() {
    return seedDemo;
  }

  public void setSeedDemo(boolean seedDemo) {
    this.seedDemo = seedDemo;
  }

  public String getFrontendOrigin() {
    return frontendOrigin;
  }

  public void setFrontendOrigin(String frontendOrigin) {
    this.frontendOrigin = frontendOrigin;
  }

  public Evolution getEvolution() {
    return evolution;
  }

  public void setEvolution(Evolution evolution) {
    this.evolution = evolution;
  }

  public static class Evolution {
    private String baseUrl = "";
    private String apiKey = "";
    private String instance = "";

    public String getBaseUrl() {
      return baseUrl == null ? "" : baseUrl.trim();
    }

    public void setBaseUrl(String baseUrl) {
      this.baseUrl = baseUrl;
    }

    public String getApiKey() {
      return apiKey == null ? "" : apiKey.trim();
    }

    public void setApiKey(String apiKey) {
      this.apiKey = apiKey;
    }

    public String getInstance() {
      return instance == null ? "" : instance.trim();
    }

    public void setInstance(String instance) {
      this.instance = instance;
    }
  }
}
