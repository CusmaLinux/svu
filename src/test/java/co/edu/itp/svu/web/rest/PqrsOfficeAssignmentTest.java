package co.edu.itp.svu.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import co.edu.itp.svu.domain.Oficina;
import co.edu.itp.svu.domain.Pqrs;
import co.edu.itp.svu.repository.OficinaRepository;
import co.edu.itp.svu.repository.PqrsRepository;
import co.edu.itp.svu.security.PqrsAuthorizationService;
import co.edu.itp.svu.service.PqrsService;
import co.edu.itp.svu.service.SvuAiOfficeSuggestionService;
import co.edu.itp.svu.service.dto.OfficeSuggestionsDTO;
import co.edu.itp.svu.service.dto.OfficeSuggestionsDTO.OfficeSuggestion;
import co.edu.itp.svu.service.dto.OficinaDTO;
import co.edu.itp.svu.service.dto.PqrsDTO;
import co.edu.itp.svu.service.mapper.PqrsMapper;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class PqrsOfficeAssignmentTest {

    private static final String CASE_ID = "case-1";
    private static final String FIRST_OFFICE = "office-1";
    private static final String SECOND_OFFICE = "office-2";
    private static final String SECOND_OFFICE_NAME = "Admisiones";

    @Mock
    private PqrsRepository cases;

    @Mock
    private OficinaRepository offices;

    @Mock
    private PqrsMapper mapper;

    @Mock
    private PqrsAuthorizationService authorization;

    @Mock
    private SvuAiOfficeSuggestionService suggestions;

    @InjectMocks
    private PqrsService service;

    private final Pqrs pqrs = new Pqrs().titulo("Certificado").descripcion("Solicito un certificado de notas.");
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var resource = new PqrsResource(service, cases, null);
        ReflectionTestUtils.setField(resource, "applicationName", "svu");
        mvc = MockMvcBuilders.standaloneSetup(resource).build();
    }

    @Test
    void returnsRankedSuggestionsWithoutChangingTheCaseAndAssignsTheSelectedOfficeById() throws Exception {
        when(cases.findById(CASE_ID)).thenReturn(Optional.of(pqrs));
        when(suggestions.suggest(pqrs.getTitulo(), pqrs.getDescripcion())).thenReturn(
            new OfficeSuggestionsDTO(
                List.of(new OfficeSuggestion(FIRST_OFFICE, "Registro", 0.6), new OfficeSuggestion(SECOND_OFFICE, SECOND_OFFICE_NAME, 0.3)),
                true,
                "test-model"
            )
        );

        mvc
            .perform(get("/api/pqrs/{id}/suggest-office", CASE_ID))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.offices[0].officeId").value(FIRST_OFFICE))
            .andExpect(jsonPath("$.offices[1].officeId").value(SECOND_OFFICE))
            .andExpect(jsonPath("$.offices[1].probability").value(0.3))
            .andExpect(jsonPath("$.requiresReview").value(true))
            .andExpect(jsonPath("$.modelVersion").value("test-model"));

        verify(authorization).requireAdministrativeCaseAccess();
        verifyNoInteractions(offices);
        assertThat(pqrs.getOficinaResponder()).isNull();

        var selected = assignmentTarget();
        when(offices.findById(SECOND_OFFICE)).thenReturn(Optional.of(selected));

        mvc
            .perform(put("/api/pqrs/{id}/office", CASE_ID).param("officeId", SECOND_OFFICE))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.oficinaResponder.id").value(SECOND_OFFICE));

        verifyAssignment(selected);
    }

    @Test
    void stillAcceptsTheLegacyOfficeName() throws Exception {
        when(cases.findById(CASE_ID)).thenReturn(Optional.of(pqrs));
        var selected = assignmentTarget();
        when(offices.findByNombre(SECOND_OFFICE_NAME)).thenReturn(selected);

        mvc
            .perform(put("/api/pqrs/{id}/office", CASE_ID).param("officeName", SECOND_OFFICE_NAME))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.oficinaResponder.id").value(SECOND_OFFICE));

        verifyAssignment(selected);
    }

    @Test
    void rejectsRequestsWithBothOfficeIdentifiersOrNeither() throws Exception {
        mvc
            .perform(put("/api/pqrs/{id}/office", CASE_ID).param("officeId", SECOND_OFFICE).param("officeName", SECOND_OFFICE_NAME))
            .andExpect(status().isBadRequest());
        mvc.perform(put("/api/pqrs/{id}/office", CASE_ID)).andExpect(status().isBadRequest());

        verifyNoInteractions(cases, offices);
    }

    @Test
    void rejectsAnUnknownOfficeIdWithoutChangingTheCase() throws Exception {
        when(cases.findById(CASE_ID)).thenReturn(Optional.of(pqrs));
        when(offices.findById(SECOND_OFFICE)).thenReturn(Optional.empty());

        mvc.perform(put("/api/pqrs/{id}/office", CASE_ID).param("officeId", SECOND_OFFICE)).andExpect(status().isNotFound());

        assertThat(pqrs.getOficinaResponder()).isNull();
        verifyNoInteractions(mapper);
    }

    private Oficina assignmentTarget() {
        var selected = new Oficina();
        selected.setId(SECOND_OFFICE);
        selected.setNombre(SECOND_OFFICE_NAME);
        var office = new OficinaDTO();
        office.setId(SECOND_OFFICE);
        office.setNombre(SECOND_OFFICE_NAME);
        var result = new PqrsDTO();
        result.setId(CASE_ID);
        result.setOficinaResponder(office);
        when(cases.replaceIfAuthorizationCurrent(any(Pqrs.class), eq(0L), eq(true))).thenReturn(true);
        when(mapper.toDto(pqrs)).thenReturn(result);
        return selected;
    }

    private void verifyAssignment(Oficina selected) {
        verify(cases).replaceIfAuthorizationCurrent(pqrs, 0L, true);
        assertThat(pqrs.getOficinaResponder()).isSameAs(selected);
        assertThat(pqrs.getAuthorizationRevision()).isEqualTo(1L);
    }
}
