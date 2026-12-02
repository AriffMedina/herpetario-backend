package mx.edu.tecdesoftware.herpetario.web.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import mx.edu.tecdesoftware.herpetario.domain.service.AssistantService;
import mx.edu.tecdesoftware.herpetario.domain.service.AssistantService.AssistantUnavailableException;
import mx.edu.tecdesoftware.herpetario.domain.service.AssistantService.ChatMessage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/assistant")
@Tag(name = "Assistant", description = "AI assistant grounded on the herpetarium data")
public class AssistantController {

    public record ChatRequest(List<ChatMessage> messages) {}

    private static final int MAX_MESSAGE_LENGTH = 1000;

    @Autowired
    private AssistantService assistantService;

    @PostMapping("/chat")
    @Operation(summary = "Ask the assistant", description = "Send the conversation; the last message is the user's question")
    @ApiResponse(responseCode = "200", description = "Assistant reply")
    @ApiResponse(responseCode = "400", description = "Empty conversation or message too long")
    @ApiResponse(responseCode = "503", description = "Assistant not configured or AI provider unavailable")
    public ResponseEntity<Map<String, String>> chat(@RequestBody ChatRequest request) {
        List<ChatMessage> messages = request == null ? null : request.messages();
        if (messages == null || messages.isEmpty() || messages.stream().anyMatch(AssistantController::invalid)) {
            return ResponseEntity.badRequest().build();
        }
        try {
            return ResponseEntity.ok(Map.of("reply", assistantService.reply(messages)));
        } catch (AssistantUnavailableException | RestClientException e) {
            // Log the cause server-side only; the client just learns the assistant is down.
            System.err.println("Assistant unavailable: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }
    }

    private static boolean invalid(ChatMessage m) {
        return m == null || m.text() == null || m.text().isBlank() || m.text().length() > MAX_MESSAGE_LENGTH;
    }
}
