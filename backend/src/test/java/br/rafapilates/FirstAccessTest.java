package br.rafapilates;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.rafapilates.auth.PasswordHasher;
import br.rafapilates.domain.StaffAccount;
import br.rafapilates.repo.StaffAccountRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class FirstAccessTest {
  private static final String CODE = "TESTE-CODIGO-LOCAL";
  private static final String MAINT_USER = "manutencao-teste";
  private static final String MAINT_PASSWORD = "senha-manutencao-teste";

  @DynamicPropertySource
  static void isolated(DynamicPropertyRegistry registry) {
    registry.add("rafa.first-access-code", () -> CODE);
    registry.add("rafa.maintenance-user", () -> MAINT_USER);
    registry.add("rafa.maintenance-password", () -> MAINT_PASSWORD);
    registry.add(
        "spring.datasource.url",
        () -> "jdbc:h2:mem:rafa-first-access;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
  }

  @Autowired MockMvc mvc;
  @Autowired StaffAccountRepository accounts;
  @Autowired PasswordHasher hasher;

  @Test
  void ownerCreatesPasswordThenResetsItWhileOtherLoginsKeepWorking() throws Exception {
    mvc.perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"usuario\":\"rafaela\",\"senha\":\"errada\"}"))
        .andExpect(status().isUnauthorized());

    mvc.perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"usuario\":\"rafaela\",\"senha\":\"" + CODE + "\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.primeiroAcesso").value(true))
        .andExpect(jsonPath("$.nome").value("Rafaela Cardoso Magalhães"));

    MvcResult created =
        mvc.perform(
                post("/api/auth/primeiro-acesso")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {"usuario":"rafaela","codigo":"%s","senha":"senha-nova-1","confirmacao":"senha-nova-1"}
                        """
                            .formatted(CODE)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.nome").value("Rafaela Cardoso Magalhães"))
            .andReturn();
    Cookie firstSession = created.getResponse().getCookie("rafa_session");
    assertThat(firstSession).isNotNull();

    StaffAccount stored = accounts.findByUsername("rafaela").orElseThrow();
    assertThat(stored.getPasswordHash()).isNotBlank().isNotEqualTo("senha-nova-1");
    assertThat(hasher.matches("senha-nova-1", stored.getPasswordHash())).isTrue();

    mvc.perform(get("/api/auth/me").cookie(firstSession))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.nome").value("Rafaela Cardoso Magalhães"));

    mvc.perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"usuario\":\"rafaela\",\"senha\":\"senha-nova-1\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.usuario").value("rafaela"));

    mvc.perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"usuario\":\"rafaela\",\"senha\":\"" + CODE + "\"}"))
        .andExpect(status().isUnauthorized());

    mvc.perform(
            post("/api/auth/redefinir-senha")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"usuario":"rafaela","codigo":"%s","senha":"senha-nova-2","confirmacao":"senha-nova-2"}
                    """
                        .formatted(CODE)))
        .andExpect(status().isOk());

    mvc.perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"usuario\":\"rafaela\",\"senha\":\"senha-nova-1\"}"))
        .andExpect(status().isUnauthorized());

    mvc.perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"usuario\":\"rafaela\",\"senha\":\"senha-nova-2\"}"))
        .andExpect(status().isOk());

    mvc.perform(
            post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"usuario\":\"equipe\",\"senha\":\"rafa123\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.usuario").value("equipe"))
        .andExpect(jsonPath("$.nome").value("equipe"));

    MvcResult maintenance =
        mvc.perform(
                post("/api/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"usuario\":\""
                            + MAINT_USER
                            + "\",\"senha\":\""
                            + MAINT_PASSWORD
                            + "\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.nome").value("Felipe Fabrasil"))
            .andReturn();
    Cookie maintenanceSession = maintenance.getResponse().getCookie("rafa_session");
    assertThat(maintenanceSession).isNotNull();
    mvc.perform(get("/api/auth/me").cookie(maintenanceSession))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.nome").value("Felipe Fabrasil"));
    mvc.perform(get("/api/dashboard").cookie(maintenanceSession)).andExpect(status().isOk());
  }
}
