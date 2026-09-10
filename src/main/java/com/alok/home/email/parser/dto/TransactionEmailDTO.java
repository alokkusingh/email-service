package com.alok.home.email.parser.dto;


import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

public record TransactionEmailDTO (
    @NotNull
    String id,
    String bank,
    @NotNull
    String description,
    double amount,
    boolean verified,
    String verifiedBy,
    boolean accepted,
    LocalDateTime timestamp
) {}
