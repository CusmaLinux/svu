package co.edu.itp.svu.web.rest;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import co.edu.itp.svu.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class ArchivoAdjuntoResourceIT {

    @Autowired
    private MockMvc mvc;

    @Test
    @WithMockUser(authorities = "ROLE_ADMIN")
    void legacyMetadataAndSearchRoutesAreClosedEvenForAdministrators() throws Exception {
        mvc.perform(get("/api/archivo-adjuntos")).andExpect(status().isForbidden());
        mvc.perform(get("/api/archivo-adjuntos/search")).andExpect(status().isForbidden());
        mvc.perform(get("/api/archivo-adjuntos/{id}", "synthetic-id")).andExpect(status().isForbidden());
        mvc.perform(post("/api/archivo-adjuntos").contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        mvc
            .perform(put("/api/archivo-adjuntos/{id}", "synthetic-id").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isForbidden());
        mvc
            .perform(patch("/api/archivo-adjuntos/{id}", "synthetic-id").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isForbidden());
        mvc.perform(delete("/api/archivo-adjuntos/{id}", "synthetic-id")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = "ROLE_ADMIN")
    void legacyPhysicalFileRoutesAndIndependentUploadsAreClosed() throws Exception {
        mvc.perform(get("/api/archivo-adjuntos/download/{name}", "synthetic-file.pdf")).andExpect(status().isForbidden());
        mvc.perform(delete("/api/archivo-adjuntos/delete/{name}", "synthetic-file.pdf")).andExpect(status().isForbidden());
        mvc
            .perform(
                delete("/api/archivo-adjuntos/delete-multiple").contentType(MediaType.APPLICATION_JSON).content("{\"fileNameList\":[]}")
            )
            .andExpect(status().isForbidden());
        mvc
            .perform(
                multipart("/api/archivo-adjuntos/upload").file(
                    new MockMultipartFile("files", "synthetic.txt", "text/plain", "safe".getBytes())
                )
            )
            .andExpect(status().isForbidden());
        mvc
            .perform(
                multipart("/api/archivo-adjuntos/subir").file(
                    new MockMultipartFile("file", "synthetic.txt", "text/plain", "safe".getBytes())
                )
            )
            .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = "ROLE_USER")
    void legacyAttachmentApiIsClosedForOrdinaryUsers() throws Exception {
        mvc.perform(get("/api/archivo-adjuntos")).andExpect(status().isForbidden());
        mvc.perform(get("/api/archivo-adjuntos/download/{name}", "synthetic-file.pdf")).andExpect(status().isForbidden());
        mvc.perform(delete("/api/archivo-adjuntos/delete/{name}", "synthetic-file.pdf")).andExpect(status().isForbidden());
    }
}
