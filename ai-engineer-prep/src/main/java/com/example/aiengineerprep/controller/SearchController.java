package com.example.aiengineerprep.controller;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
public class SearchController {

    private final VectorStore vectorStore;

    public SearchController(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    @GetMapping("/search")
    public List<Map<String, Object>> search(@RequestParam String q,
                                     @RequestParam(defaultValue = "3") int topK,
                                     @RequestParam(defaultValue = "0.0") double threshold) {
        List<Document> results = vectorStore.similaritySearch(
                SearchRequest.builder().query(q).topK(topK).similarityThreshold(threshold).build());

        return results.stream()
                .map(d -> Map.<String, Object>of(
                        "text", d.getText(),
                        "score", d.getScore(),
                        "metadata", d.getMetadata()))
                .toList();
    }

    @GetMapping("/eval/retrieval")
    public Map<String, Object> evalRetrieval() {
        Map<String, String> cases = new LinkedHashMap<>();
        cases.put("How many vacation days do I get?", "20 days of paid vacation");
        cases.put("Can I carry over unused vacation?", "carried over");
        cases.put("How many days can I work from home?", "three days per week");
        cases.put("When must expense reports be submitted?", "within 30 days");
        cases.put("Do I need receipts for expenses?", "Receipts are required");
        cases.put("How much is the training reimbursement?", "1,000 dollars");
        cases.put("When does health insurance start?", "first day of the month");
        cases.put("What is the on-call pay?", "150 dollars");
        cases.put("How often are laptops replaced?", "three years");
        cases.put("How long is parental leave for the primary caregiver?", "16 weeks");
        cases.put("Who do I tell about a phishing email?", "security team");
        cases.put("When are performance reviews held?", "June and December");

        int hitAt1 = 0, hitAt3 = 0;
        List<String> misses = new ArrayList<>();
        for (Map.Entry<String, String> c : cases.entrySet()) {
            List<Document> results = vectorStore.similaritySearch(
                    SearchRequest.builder().query(c.getKey()).topK(3).build());
            boolean top1 = !results.isEmpty() && results.get(0).getText().contains(c.getValue());
            boolean top3 = results.stream().anyMatch(d -> d.getText().contains(c.getValue()));
            if (top1) hitAt1++;
            if (top3) hitAt3++;
            if (!top3) misses.add(c.getKey());
        }
        return Map.of("cases", cases.size(), "hitAt1", hitAt1, "hitAt3", hitAt3, "misses", misses);
    }
}
