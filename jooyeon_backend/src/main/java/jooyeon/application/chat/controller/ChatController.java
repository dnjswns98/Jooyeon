package jooyeon.application.chat.controller;

import jooyeon.application.chat.dto.response.ChatbotResponseDto;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;  
import jooyeon.common.external.fastapi.FastApiClient;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/chat")
@RequiredArgsConstructor
@Tag(name = "Chat Proxy")
public class ChatController {

    private final FastApiClient fastApiClient;

    @Operation(
    	    summary = "FastAPI 챗봇 요청 프록시",
    	    requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
    	        required = true,
    	        content = @Content(
    	            mediaType = "application/json",
    	            schema = @Schema(example = "{\"message\":\"안녕\"}")
    	        )
    	    )
    	)
    	@PostMapping(
    	    value = "/chatbot",
    	    consumes = MediaType.APPLICATION_JSON_VALUE,
    	    produces = MediaType.APPLICATION_JSON_VALUE
    	)
    public ResponseEntity<ChatbotResponseDto> chatbot(@RequestBody Map<String, Object> body) {
        ChatbotResponseDto response = fastApiClient.chatbot(body);
        return ResponseEntity.ok(response);
    }
}