package co.edu.itp.svu.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServiceUnavailable;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import co.edu.itp.svu.repository.OficinaRepository;
import co.edu.itp.svu.repository.projection.OfficeOptionProjection;
import co.edu.itp.svu.service.dto.OfficeSuggestionsDTO.OfficeSuggestion;
import java.net.SocketTimeoutException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

class SvuAiOfficeSuggestionServiceTest {

    private static final String BASE_URL = "http://svu-ai.test:8000";
    private final OficinaRepository offices = mock(OficinaRepository.class);
    private MockRestServiceServer server;
    private SvuAiOfficeSuggestionService service;

    @BeforeEach
    void setUp() {
        var builder = RestClient.builder().baseUrl(BASE_URL);
        server = MockRestServiceServer.bindTo(builder).build();
        service = new SvuAiOfficeSuggestionService(offices, builder.build(), true);
    }

    @Test
    void keepsRankingAndUsesCanonicalOfficeNames() {
        givenCatalog(
            new OfficeOptionProjection("office-1", "Ventanilla Unica"),
            new OfficeOptionProjection("office-2", "Registro y Control Académico"),
            new OfficeOptionProjection("office-3", "Admisiones")
        );
        server
            .expect(requestTo(BASE_URL + "/predict"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(
                content()
                    .json(
                        """
                        {"titulo":"Certificado","descripcion":"Solicito un certificado de notas."}
                        """,
                        true
                    )
            )
            .andRespond(
                withSuccess(
                    """
                    {"oficina":"Ventanilla Única","confianza":0.41,"top3":[
                      {"oficina":"  Ventanilla  Única ","probabilidad":0.41},
                      {"oficina":"REGISTRO Y CONTROL ACADEMICO","probabilidad":0.36},
                      {"oficina":"Admisiones","probabilidad":0.12}
                    ],"requiere_revision":true,"version_modelo":"v6-distilbeto-seed42-v1"}
                    """,
                    MediaType.APPLICATION_JSON
                )
            );

        var result = service.suggest("Certificado", "Solicito un certificado de notas.");

        assertThat(result.offices()).containsExactly(
            new OfficeSuggestion("office-1", "Ventanilla Unica", 0.41),
            new OfficeSuggestion("office-2", "Registro y Control Académico", 0.36),
            new OfficeSuggestion("office-3", "Admisiones", 0.12)
        );
        assertThat(result.requiresReview()).isTrue();
        assertThat(result.modelVersion()).isEqualTo("v6-distilbeto-seed42-v1");
        server.verify();
    }

    @Test
    void skipsUnknownAndAmbiguousOfficesAndRequiresReview() {
        givenCatalog(
            new OfficeOptionProjection("office-1", "Admisiones"),
            new OfficeOptionProjection("office-2", "Registro"),
            new OfficeOptionProjection("office-3", "Régistro")
        );
        server
            .expect(requestTo(BASE_URL + "/predict"))
            .andRespond(
                withSuccess(
                    """
                    {"top3":[
                      {"oficina":"No existe","probabilidad":0.65},
                      {"oficina":"Registro","probabilidad":0.20},
                      {"oficina":"Admisiones","probabilidad":0.10}
                    ],"requiere_revision":false,"version_modelo":"synthetic"}
                    """,
                    MediaType.APPLICATION_JSON
                )
            );

        var result = service.suggest("Certificado", "Solicito un certificado de notas.");

        assertThat(result.offices()).containsExactly(new OfficeSuggestion("office-1", "Admisiones", 0.10));
        assertThat(result.requiresReview()).isTrue();
        server.verify();
    }

    @Test
    void returnsUnavailableForUpstreamFailure() {
        server.expect(requestTo(BASE_URL + "/predict")).andRespond(withServiceUnavailable());
        assertUnavailable();
    }

    @Test
    void returnsUnavailableForReadTimeout() {
        server
            .expect(requestTo(BASE_URL + "/predict"))
            .andRespond(request -> {
                throw new SocketTimeoutException();
            });
        assertUnavailable();
    }

    @Test
    void returnsUnavailableForInvalidPrediction() {
        server.expect(requestTo(BASE_URL + "/predict")).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        assertUnavailable();
    }

    @Test
    void skipsInferenceWhenTheCaseHasNoDescription() {
        assertThat(service.suggest("Certificado", "  ").offices()).isEmpty();
        verifyNoInteractions(offices);
        server.verify();
    }

    private void assertUnavailable() {
        assertThatThrownBy(() -> service.suggest("Certificado", "Solicito un certificado de notas.")).isInstanceOfSatisfying(
            ResponseStatusException.class,
            ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)
        );
        verifyNoInteractions(offices);
        server.verify();
    }

    private void givenCatalog(OfficeOptionProjection... entries) {
        when(offices.findOptions(Pageable.unpaged())).thenReturn(new PageImpl<>(List.of(entries)));
    }
}
