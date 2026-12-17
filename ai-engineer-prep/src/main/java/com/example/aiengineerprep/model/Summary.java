package com.example.aiengineerprep.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record Summary(
        @NotBlank @Size(max = 80) String title,
        @NotEmpty @Size(max = 5) List<@NotBlank String> bulletPoints,
        @NotNull Sentiment sentiment) {

    public enum Sentiment { POSITIVE, NEUTRAL, NEGATIVE }
}