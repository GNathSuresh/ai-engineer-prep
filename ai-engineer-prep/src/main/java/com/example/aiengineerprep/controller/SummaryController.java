package com.example.aiengineerprep.controller;

import com.example.aiengineerprep.model.Summary;
import com.example.aiengineerprep.service.SummaryService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SummaryController {

    private final SummaryService service;

    SummaryController(SummaryService service) { this.service = service; }

    @PostMapping(value = "/summarize", consumes = MediaType.TEXT_PLAIN_VALUE)
    public Summary summarize(@RequestBody String text) {
        return service.summarize(text);
    }

    @PostMapping(value = "/summarize-raw", consumes = MediaType.TEXT_PLAIN_VALUE)
    public String raw(@RequestBody String text) {
        return service.raw(text);
    }
}