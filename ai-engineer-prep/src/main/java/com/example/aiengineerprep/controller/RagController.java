package com.example.aiengineerprep.controller;

import com.example.aiengineerprep.service.RagService;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class RagController {

    private final RagService ragService;
    private final ChatClient chatClient;
    private final VectorStore vectorStore;

    public RagController(RagService ragService, ChatClient.Builder builder, VectorStore vectorStore) {
        this.ragService = ragService;
        this.chatClient = builder.build();
        this.vectorStore = vectorStore;
    }

    @GetMapping("/ask")
    public RagService.Answer ask(@RequestParam String q) {
        return ragService.ask(q);
    }

    @GetMapping("/ask-advisor")
    public String askAdvisor(@RequestParam String q,@Value("${app.rag.threshold:0.5}") double threshold) {
        return chatClient.prompt()
                .system(RagService.SYSTEM_PROMPT)
                .advisors(QuestionAnswerAdvisor.builder(vectorStore)
                        .searchRequest(SearchRequest.builder().topK(3).similarityThreshold(threshold).build())
                        .build())
                .user(q)
                .call()
                .content();
    }
}
