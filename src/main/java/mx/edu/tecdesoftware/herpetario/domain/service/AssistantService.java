package mx.edu.tecdesoftware.herpetario.domain.service;

import mx.edu.tecdesoftware.herpetario.domain.Reptile;
import mx.edu.tecdesoftware.herpetario.domain.Species;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

/**
 * Answers keepers' questions with Gemini, grounded on the herpetarium's own data.
 * The API key stays on the server (application-dev.properties); the app never sees it.
 */
@Service
public class AssistantService {

    public record ChatMessage(String role, String text) {}

    public static class AssistantUnavailableException extends RuntimeException {
        public AssistantUnavailableException(String message) { super(message); }
    }

    private static final int MAX_HISTORY = 12;

    @Autowired
    private ReptileService reptileService;

    @Value("${gemini.api-key:}")
    private String apiKey;

    @Value("${gemini.model:gemini-flash-lite-latest}")
    private String model;

    private final RestClient gemini = RestClient.create("https://generativelanguage.googleapis.com");

    public String reply(List<ChatMessage> messages) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new AssistantUnavailableException("gemini.api-key is not configured");
        }
        // Only the latest turns: keeps the request small and the cost bounded.
        List<ChatMessage> recent = messages.subList(Math.max(0, messages.size() - MAX_HISTORY), messages.size());
        Map<String, Object> body = Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", systemPrompt()))),
                "contents", recent.stream()
                        .map(m -> Map.of(
                                "role", "model".equals(m.role()) ? "model" : "user",
                                "parts", List.of(Map.of("text", m.text()))))
                        .toList());
        Map<?, ?> response = gemini.post()
                .uri("/v1beta/models/{model}:generateContent", model)
                .header("x-goog-api-key", apiKey)
                .body(body)
                .retrieve()
                .body(Map.class);
        return extractText(response);
    }

    @SuppressWarnings("unchecked") // Gemini's JSON is read as nested maps on purpose: no DTOs for one field.
    private static String extractText(Map<?, ?> response) {
        try {
            var candidate = ((List<Map<String, Object>>) response.get("candidates")).getFirst();
            var parts = (List<Map<String, Object>>) ((Map<String, Object>) candidate.get("content")).get("parts");
            return String.valueOf(parts.getFirst().get("text")).trim();
        } catch (RuntimeException e) {
            throw new AssistantUnavailableException("Unexpected Gemini response");
        }
    }

    private String systemPrompt() {
        LocalDate today = LocalDate.now();
        StringBuilder data = new StringBuilder();
        for (Reptile r : reptileService.getAll()) {
            Species s = r.getSpecies();
            data.append("- ").append(r.getName())
                    .append(" | species: ").append(s.getCommonName()).append(" (").append(s.getScientificName()).append(")")
                    .append(" | sex: ").append(r.getSex() == null ? "unknown" : r.getSex())
                    .append(" | born: ").append(r.getBirthDate() == null ? "unknown" : r.getBirthDate())
                    .append(" | weight g: ").append(r.getWeightGrams() == null ? "unknown" : r.getWeightGrams())
                    .append(" | last meal: ").append(r.getLastFeeding() == null ? "never recorded" : r.getLastFeeding())
                    .append(" | ").append(feedingStatus(r, today))
                    .append(" | temp ").append(s.getMinTemperature()).append("-").append(s.getMaxTemperature()).append(" C")
                    .append(" | humidity ").append(s.getMinHumidity()).append("-").append(s.getMaxHumidity()).append(" %")
                    .append(" | diet: ").append(s.getDiet())
                    .append(r.getNotes() == null ? "" : " | notes: " + r.getNotes())
                    .append('\n');
        }
        return """
                You are the assistant of a virtual herpetarium app where keepers track their pet reptiles.
                Today is %s. Answer using ONLY the collection below plus general, well-established reptile husbandry.
                If the data does not answer the question, say so. Never invent animals or dates.
                Reply in the same language as the user, briefly (at most 5 short sentences or a short list).

                Collection:
                %s""".formatted(today, data);
    }

    private static String feedingStatus(Reptile r, LocalDate today) {
        if (r.getLastFeeding() == null) return "feeding due now";
        long days = r.getSpecies().getFeedingIntervalDays() - ChronoUnit.DAYS.between(r.getLastFeeding(), today);
        return days <= 0 ? "feeding due now" : "next meal in " + days + " days";
    }
}
