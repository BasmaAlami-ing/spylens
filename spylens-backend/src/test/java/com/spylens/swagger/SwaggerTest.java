package com.spylens.swagger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SwaggerTest {

    @Autowired MockMvc mockMvc;

    @Test
    void api_docs_returns_200() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
               .andExpect(status().isOk())
               .andExpect(content().contentTypeCompatibleWith("application/json"));
    }

    @Test
    void api_docs_contains_auth_endpoints() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
               .andExpect(status().isOk())
               .andExpect(jsonPath("$.paths['/auth/register']").exists())
               .andExpect(jsonPath("$.paths['/auth/login']").exists())
               .andExpect(jsonPath("$.paths['/auth/me']").exists());
    }

    @Test
    void api_docs_contains_jwt_security_scheme() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
               .andExpect(status().isOk())
               .andExpect(jsonPath("$.components.securitySchemes.bearerAuth").exists())
               .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
               .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.bearerFormat").value("JWT"));
    }

    @Test
    void swagger_ui_index_is_accessible() throws Exception {
        // /swagger-ui/index.html est déclaré public dans SecurityConfig
        mockMvc.perform(get("/swagger-ui/index.html"))
               .andExpect(status().isOk());
    }
}
