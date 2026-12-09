package com.los.customerRequest;
import jakarta.validation.constraints.NotBlank;
public record AddActivityRequest(@NotBlank String description) { }
