package com.example.aiengineerprep.controller;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.http.MediaType;
import reactor.core.publisher.Flux;

@RestController
public class ChatController {

    private final ChatClient chatClient;
    private static final Logger log = LoggerFactory.getLogger(ChatController.class);
    private static final String SYSTEM_PROMPT =
            "If you are not sure then say I do'nt know.";

    public ChatController(ChatClient.Builder builder) {
        this.chatClient = builder.build();
    }

    @GetMapping("/chat")
    public String chat(@RequestParam String message,@RequestParam(defaultValue = "0.7") double temperature) {
        ChatResponse response = chatClient.prompt()
                .system(SYSTEM_PROMPT)
                .user(message)
                .options(ChatOptions.builder().temperature(temperature))
                .call()
                .chatResponse();
        log.info("Token usage: {}", response.getMetadata().getUsage());
        return response.getResult().getOutput().getText();
    }

    @GetMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> stream(@RequestParam String message) {
        return chatClient.prompt()
                .user(message)
                .stream()
                .content();
    }
}
