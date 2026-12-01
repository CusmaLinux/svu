package co.edu.itp.svu.service;

import co.edu.itp.svu.repository.OficinaRepository;
import co.edu.itp.svu.repository.projection.OfficeOptionProjection;
import co.edu.itp.svu.service.dto.OfficeSuggestionsDTO;
import co.edu.itp.svu.service.dto.OfficeSuggestionsDTO.OfficeSuggestion;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SvuAiOfficeSuggestionService {

    private static final Logger LOG = LoggerFactory.getLogger(SvuAiOfficeSuggestionService.class);
    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);

    private final OficinaRepository officeRepository;
    private final RestClient client;
    private final boolean enabled;

    @Autowired
    public SvuAiOfficeSuggestionService(
        OficinaRepository officeRepository,
        RestClient.Builder builder,
        @Value("${svu.ai.base-url:}") String baseUrl,
        @Value("${svu.ai.connect-timeout-ms:1000}") int connectTimeoutMs,
        @Value("${svu.ai.read-timeout-ms:5000}") int readTimeoutMs
    ) {
        this(officeRepository, buildClient(builder, baseUrl, connectTimeoutMs, readTimeoutMs), StringUtils.hasText(baseUrl));
    }

    SvuAiOfficeSuggestionService(OficinaRepository officeRepository, RestClient client, boolean enabled) {
        this.officeRepository = officeRepository;
        this.client = client;
        this.enabled = enabled;
    }

    private static RestClient buildClient(RestClient.Builder builder, String baseUrl, int connectTimeoutMs, int readTimeoutMs) {
        if (connectTimeoutMs <= 0 || readTimeoutMs <= 0) {
            throw new IllegalArgumentException("SVU AI timeouts must be positive");
        }
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeoutMs);
        factory.setReadTimeout(readTimeoutMs);
        return builder.baseUrl(baseUrl.strip()).requestFactory(factory).build();
    }

    public OfficeSuggestionsDTO suggest(String title, String description) {
        if (!enabled) {
            throw unavailable();
        }
        if (!StringUtils.hasText(description)) {
            return new OfficeSuggestionsDTO(List.of(), true, null);
        }

        Prediction prediction;
        try {
            prediction = client
                .post()
                .uri("/predict")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new PredictionRequest(limit(title, 500), limit(description, 20_000)))
                .retrieve()
                .body(Prediction.class);
        } catch (RestClientException ex) {
            LOG.warn("SVU AI prediction failed ({})", ex.getClass().getSimpleName());
            throw unavailable();
        }

        if (!validPrediction(prediction)) {
            LOG.warn("SVU AI returned an invalid prediction");
            throw unavailable();
        }

        var catalog = officeRepository.findOptions(Pageable.unpaged()).getContent();
        var suggestions = new ArrayList<OfficeSuggestion>();
        var suggestedIds = new HashSet<String>();
        for (Candidate candidate : prediction.top3()) {
            String label = normalize(candidate.oficina());
            List<OfficeOptionProjection> matches = catalog
                .stream()
                .filter(office -> StringUtils.hasText(office.nombre()) && normalize(office.nombre()).equals(label))
                .toList();

            if (matches.size() == 1) {
                OfficeOptionProjection office = matches.get(0);
                if (suggestedIds.add(office.id())) {
                    suggestions.add(new OfficeSuggestion(office.id(), office.nombre(), candidate.probabilidad()));
                }
            }
        }

        return new OfficeSuggestionsDTO(
            suggestions,
            prediction.requiresReview() || suggestions.size() < prediction.top3().size(),
            prediction.modelVersion()
        );
    }

    private static boolean validPrediction(Prediction prediction) {
        return (
            prediction != null &&
            prediction.top3() != null &&
            !prediction.top3().isEmpty() &&
            prediction.top3().size() <= 3 &&
            prediction.requiresReview() != null &&
            StringUtils.hasText(prediction.modelVersion()) &&
            prediction.top3().stream().allMatch(SvuAiOfficeSuggestionService::validCandidate)
        );
    }

    private static boolean validCandidate(Candidate candidate) {
        return (
            candidate != null &&
            StringUtils.hasText(candidate.oficina()) &&
            candidate.probabilidad() != null &&
            candidate.probabilidad() >= 0 &&
            candidate.probabilidad() <= 1
        );
    }

    private static String normalize(String name) {
        String decomposed = Normalizer.normalize(name, Normalizer.Form.NFD);
        String plainName = DIACRITICS.matcher(decomposed).replaceAll("");
        return WHITESPACE.matcher(plainName).replaceAll(" ").trim().toLowerCase(Locale.ROOT);
    }

    private static String limit(String text, int maxCodePoints) {
        if (text == null) {
            return "";
        }
        int end = text.offsetByCodePoints(0, Math.min(maxCodePoints, text.codePointCount(0, text.length())));
        return text.substring(0, end);
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Office suggestions are unavailable");
    }

    private record PredictionRequest(String titulo, String descripcion) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Prediction(
        List<Candidate> top3,
        @JsonProperty("requiere_revision") Boolean requiresReview,
        @JsonProperty("version_modelo") String modelVersion
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Candidate(String oficina, Double probabilidad) {}
}
