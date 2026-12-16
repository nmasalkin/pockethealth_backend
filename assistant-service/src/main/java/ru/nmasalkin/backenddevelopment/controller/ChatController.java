package ru.nmasalkin.backenddevelopment.controller;

import io.swagger.v3.oas.annotations.Operation;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.RequestHeader;
import java.util.UUID;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import ru.nmasalkin.backenddevelopment.dto.ChatHistoryResponse;
import ru.nmasalkin.backenddevelopment.dto.ChatRequestDto;
import ru.nmasalkin.backenddevelopment.dto.ChatResponseDto;
import ru.nmasalkin.backenddevelopment.service.ChatService;

@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
@Tag(name = "Chat", description = "The final points for interacting with a medical chat.")
public class ChatController {
    private final ChatService chatService;

    @Operation(
            summary = "Send a message to chat",
            description = "Sends a text message to the AI model and returns the generated answer"
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Message processed successfully",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ChatResponseDto.class))),
            @ApiResponse(responseCode = "400", description = "Invalid input data",
                    content = @Content),
            @ApiResponse(responseCode = "500", description = "Internal server error",
                    content = @Content)
    })
    @PostMapping("/send_question")
    public ChatResponseDto sendQuestion(@AuthenticationPrincipal UUID userId,
                                        @RequestHeader("Authorization") String authorization,
                                        @RequestBody ChatRequestDto request) {
        String answer = chatService.askGpt(userId, authorization, request.getMessage());
        return new ChatResponseDto(answer);
    }

    @Operation(
            summary = "Get chat history",
            description = "Retrieve the user's latest chat history (up to 20 messages)"
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Chat history fetched successfully",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ChatHistoryResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid user data",
                    content = @Content),
            @ApiResponse(responseCode = "404", description = "User not found",
                    content = @Content),
            @ApiResponse(responseCode = "500", description = "Internal server error",
                    content = @Content)
    })
    @GetMapping("/chat_history")
    public ChatHistoryResponse getChatHistory(@AuthenticationPrincipal UUID userId) {
        return chatService.getChatHistory(userId);
    }
}
