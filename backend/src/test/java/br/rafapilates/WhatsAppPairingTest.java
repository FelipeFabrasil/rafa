package br.rafapilates;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class WhatsAppPairingTest {
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper mapper;

  @Test
  void pairingRoutesFailSafelyWhenEvolutionIsUnset() throws Exception {
    mvc.perform(get("/api/whatsapp/status")).andExpect(status().isUnauthorized());

    Cookie session = login();

    MvcResult statusResult =
        mvc.perform(get("/api/whatsapp/status").cookie(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.configured").value(false))
            .andExpect(jsonPath("$.connected").value(false))
            .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("não configurada")))
            .andReturn();
    assertNoApiKey(statusResult);

    MvcResult qrResult =
        mvc.perform(get("/api/whatsapp/qr").cookie(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.configured").value(false))
            .andExpect(jsonPath("$.qrBase64").doesNotExist())
            .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("não configurada")))
            .andReturn();
    assertNoApiKey(qrResult);

    MvcResult codeResult =
        mvc.perform(
                post("/api/whatsapp/pairing-code")
                    .cookie(session)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"phone\":\"11987654321\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.configured").value(false))
            .andExpect(jsonPath("$.pairingCode").doesNotExist())
            .andReturn();
    assertNoApiKey(codeResult);

    mvc.perform(post("/api/whatsapp/instance").cookie(session))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.configured").value(false));

    mvc.perform(post("/api/whatsapp/disconnect").cookie(session))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.configured").value(false))
        .andExpect(jsonPath("$.connected").value(false));
  }

  private void assertNoApiKey(MvcResult result) throws Exception {
    String body = result.getResponse().getContentAsString();
    assertThat(body).doesNotContain("apikey");
    JsonNode json = mapper.readTree(body);
    assertThat(json.has("apiKey")).isFalse();
    assertThat(json.has("apiKeyDefined")).isFalse();
    assertThat(json.path("detail").asText("")).doesNotContain("test-key");
  }

  private Cookie login() throws Exception {
    MvcResult result =
        mvc.perform(
                post("/api/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"usuario\":\"equipe\",\"senha\":\"rafa123\"}"))
            .andExpect(status().isOk())
            .andReturn();
    Cookie cookie = result.getResponse().getCookie("rafa_session");
    assertThat(cookie).isNotNull();
    return cookie;
  }
}
