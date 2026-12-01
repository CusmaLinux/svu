package co.edu.itp.svu.service.dto;

import java.util.List;

public record OfficeSuggestionsDTO(List<OfficeSuggestion> offices, boolean requiresReview, String modelVersion) {
    public record OfficeSuggestion(String officeId, String officeName, double probability) {}
}
