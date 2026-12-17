package com.example.aiengineerprep.config;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component
public class KnowledgeLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeLoader.class);

    private final VectorStore vectorStore;
    private final String strategy;

    public KnowledgeLoader(VectorStore vectorStore,
                    @Value("${app.chunking.strategy:paragraph}") String strategy) {
        this.vectorStore = vectorStore;
        this.strategy = strategy;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        String content = new ClassPathResource("knowledge/policies.txt")
                .getContentAsString(StandardCharsets.UTF_8);

        List<Document> chunks = new ArrayList<>();
        int index = 0;
        for (String piece : split(content)) {
            chunks.add(new Document(piece,
                    Map.of("source", "policies.txt", "chunk", index++, "strategy", strategy)));
        }
        vectorStore.add(chunks);
        log.info("Ingested {} chunks using '{}' strategy", chunks.size(), strategy);
    }

    private List<String> split(String content) {
        String[] parts = switch (strategy) {
            case "line" -> content.split("\\R");
            case "sentence" -> content.split("(?<=[.!?])\\s+");
            default -> content.split("\\R\\s*\\R"); // paragraph
        };
        return Arrays.stream(parts)
                .map(String::strip)
                .filter(s -> !s.isBlank())
                .toList();
    }
}