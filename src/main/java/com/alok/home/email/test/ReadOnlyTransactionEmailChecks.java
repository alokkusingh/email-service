package com.alok.home.email.test;

import com.alok.home.email.entity.impl.TransactionEmail;
import com.alok.home.email.parser.dto.TransactionEmailDTO;
import com.alok.home.email.repository.TransactionEmailRepository;
import com.alok.home.email.service.TransactionEmailService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

@Service
public class ReadOnlyTransactionEmailChecks {

    private final TransactionEmailRepository transactionEmailRepository;
    private final TransactionEmailService transactionEmailService;

    public ReadOnlyTransactionEmailChecks(
            TransactionEmailRepository transactionEmailRepository,
            TransactionEmailService transactionEmailService
    ) {
        this.transactionEmailRepository = transactionEmailRepository;
        this.transactionEmailService = transactionEmailService;
    }

    @Transactional(readOnly = true)
    public Summary runChecks() {
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || !TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
            throw new IllegalStateException("Checks must run inside a read-only transaction");
        }

        List<TransactionEmail> records = new ArrayList<>();
        List<GroupResult> groupResults = new ArrayList<>();
        verifyGroup(Boolean.TRUE, "verified", records, groupResults);
        verifyGroup(Boolean.FALSE, "unverified", records, groupResults);

        return new Summary(
                records.size(),
                count(records, record -> record.getTimestamp() == null),
                count(records, record -> record.getBank() == null),
                count(records, record -> record.getDescription() == null),
                count(records, record -> record.getVerifiedBy() == null),
                count(records, record -> record.getEmail() == null),
                count(records, record -> record.getSubject() == null),
                count(records, record -> record.getAmount() == 0.0),
                count(records, record -> record.getAmount() < 0.0),
                groupResults
        );
    }

    private void verifyGroup(
            Boolean verified,
            String label,
            List<TransactionEmail> records,
            List<GroupResult> groupResults
    ) {
        List<TransactionEmail> repositoryRows = transactionEmailRepository
                .findTop100ByVerifiedOrderByTimestampDescIdDesc(verified);
        List<TransactionEmailDTO> serviceRows = transactionEmailService.getLatestTransactions(verified);
        List<TransactionEmailDTO> repeatedServiceRows = transactionEmailService.getLatestTransactions(verified);

        if (repositoryRows.size() > 100 || serviceRows.size() > 100) {
            throw new IllegalStateException(label + " query exceeded the row limit");
        }
        if (!serviceRows.equals(repeatedServiceRows)) {
            throw new IllegalStateException(label + " query was not repeatable");
        }
        if (repositoryRows.size() != serviceRows.size()) {
            throw new IllegalStateException(label + " repository and service result sizes differ");
        }

        for (int i = 0; i < repositoryRows.size(); i++) {
            TransactionEmail record = repositoryRows.get(i);
            TransactionEmailDTO dto = serviceRows.get(i);
            if (record.isVerified() != verified
                    || !Objects.equals(record.getId(), dto.id())
                    || !Objects.equals(record.getBank(), dto.bank())
                    || !Objects.equals(record.getDescription(), dto.description())
                    || Double.compare(record.getAmount(), dto.amount()) != 0
                    || record.isVerified() != dto.verified()
                    || !Objects.equals(record.getVerifiedBy(), dto.verifiedBy())
                    || record.isAccepted() != dto.accepted()
                    || !Objects.equals(record.getTimestamp(), dto.timestamp())) {
                throw new IllegalStateException(label + " repository-to-service mapping check failed");
            }
        }
        records.addAll(repositoryRows);
        groupResults.add(new GroupResult(label, verified, repositoryRows.size()));
    }

    private int count(List<TransactionEmail> records, Predicate<TransactionEmail> predicate) {
        return (int) records.stream().filter(predicate).count();
    }

    public record Summary(
            int checkedRows,
            int nullTimestampRows,
            int nullBankRows,
            int nullDescriptionRows,
            int nullVerifiedByRows,
            int nullEmailRows,
            int nullSubjectRows,
            int zeroAmountRows,
            int negativeAmountRows,
            List<GroupResult> groupResults
    ) {
        public Summary(
                int checkedRows,
                int nullTimestampRows,
                int nullBankRows,
                int nullDescriptionRows,
                int nullVerifiedByRows,
                int nullEmailRows,
                int nullSubjectRows,
                int zeroAmountRows,
                int negativeAmountRows
        ) {
            this(checkedRows, nullTimestampRows, nullBankRows, nullDescriptionRows, nullVerifiedByRows,
                    nullEmailRows, nullSubjectRows, zeroAmountRows, negativeAmountRows, List.of());
        }

        public Summary {
            groupResults = List.copyOf(groupResults);
        }
    }

    public record GroupResult(String label, boolean verified, int rows) {
    }
}