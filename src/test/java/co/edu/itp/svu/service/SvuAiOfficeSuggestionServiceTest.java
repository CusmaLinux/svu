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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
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
        assertUnavailable(service);
    }

    @Test
    void returnsUnavailableForReadTimeout() {
        server
            .expect(requestTo(BASE_URL + "/predict"))
            .andRespond(request -> {
                throw new SocketTimeoutException();
            });
        assertUnavailable(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{}",
        """
        {"top3":[],"requiere_revision":false,"version_modelo":"synthetic"}
        """,
        """
        {"top3":[{"oficina":"Registro","probabilidad":0.6}],"version_modelo":"synthetic"}
        """,
        """
        {"top3":[{"oficina":"Registro","probabilidad":0.6}],"requiere_revision":false,"version_modelo":" "}
        """,
        """
        {"top3":[null],"requiere_revision":false,"version_modelo":"synthetic"}
        """,
        """
        {"top3":[{"oficina":" ","probabilidad":0.6}],"requiere_revision":false,"version_modelo":"synthetic"}
        """,
        """
        {"top3":[{"oficina":"Registro"}],"requiere_revision":false,"version_modelo":"synthetic"}
        """,
        """
        {"top3":[{"oficina":"Registro","probabilidad":-0.1}],"requiere_revision":false,"version_modelo":"synthetic"}
        """,
        """
        {"top3":[{"oficina":"Registro","probabilidad":1.1}],"requiere_revision":false,"version_modelo":"synthetic"}
        """,
    })
    void returnsUnavailableForInvalidPrediction(String response) {
        server.expect(requestTo(BASE_URL + "/predict")).andRespond(withSuccess(response, MediaType.APPLICATION_JSON));
        assertUnavailable(service);
    }

    @Test
    void returnsUnavailableWhenNoEndpointIsConfigured() {
        var disabled = new SvuAiOfficeSuggestionService(offices, RestClient.builder(), " ", 1000, 5000);
        assertUnavailable(disabled);
    }

    @ParameterizedTest
    @CsvSource({ "0, 5000", "1000, -1" })
    void rejectsNonPositiveTimeouts(int connectTimeout, int readTimeout) {
        assertThatThrownBy(() ->
            new SvuAiOfficeSuggestionService(offices, RestClient.builder(), BASE_URL, connectTimeout, readTimeout)
        ).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void truncatesOnCodePointBoundariesAndKeepsTheModelsReviewDecisionForACompleteMatch() {
        String description = "a".repeat(19_999) + "😀";
        givenCatalog(new OfficeOptionProjection("unused", " "), new OfficeOptionProjection("office-1", "Registro"));
        server
            .expect(requestTo(BASE_URL + "/predict"))
            .andExpect(content().json("{\"titulo\":\"\",\"descripcion\":\"" + description + "\"}", true))
            .andRespond(
                withSuccess(
                    """
                    {"top3":[{"oficina":"Registro","probabilidad":1}],"requiere_revision":false,"version_modelo":"synthetic"}
                    """,
                    MediaType.APPLICATION_JSON
                )
            );

        var result = service.suggest(null, description + "discarded");

        assertThat(result.offices()).containsExactly(new OfficeSuggestion("office-1", "Registro", 1.0));
        assertThat(result.requiresReview()).isFalse();
        server.verify();
    }

    @Test
    void doesNotSuggestTheSameOfficeTwiceWhenEquivalentLabelsAreReturned() {
        givenCatalog(new OfficeOptionProjection("office-1", "Registro"));
        server
            .expect(requestTo(BASE_URL + "/predict"))
            .andRespond(
                withSuccess(
                    """
                    {"top3":[
                      {"oficina":"Registro","probabilidad":0.6},
                      {"oficina":"Régistro","probabilidad":0.2}
                    ],"requiere_revision":false,"version_modelo":"synthetic"}
                    """,
                    MediaType.APPLICATION_JSON
                )
            );

        var result = service.suggest("Certificado", "Solicito un certificado de notas.");

        assertThat(result.offices()).containsExactly(new OfficeSuggestion("office-1", "Registro", 0.6));
        assertThat(result.requiresReview()).isTrue();
        server.verify();
    }

    @Test
    void skipsInferenceWhenTheCaseHasNoDescription() {
        assertThat(service.suggest("Certificado", "  ").offices()).isEmpty();
        verifyNoInteractions(offices);
        server.verify();
    }

    private void assertUnavailable(SvuAiOfficeSuggestionService subject) {
        assertThatThrownBy(() -> subject.suggest("Certificado", "Solicito un certificado de notas.")).isInstanceOfSatisfying(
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
