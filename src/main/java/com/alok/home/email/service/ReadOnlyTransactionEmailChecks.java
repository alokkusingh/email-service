package com.alok.home.email.service;

import com.alok.home.email.repository.TransactionEmailRepository;

public class ReadOnlyTransactionEmailChecks extends com.alok.home.email.test.ReadOnlyTransactionEmailChecks {

    public ReadOnlyTransactionEmailChecks(
            TransactionEmailRepository transactionEmailRepository,
            TransactionEmailService transactionEmailService
    ) {
        super(transactionEmailRepository, transactionEmailService);
    }
}