package com.alok.home.email.service;

import com.alok.home.email.entity.impl.TransactionEmail;
import com.alok.home.email.parser.dto.TransactionEmailDTO;
import com.alok.home.email.repository.TransactionEmailRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import({ReadOnlyTransactionEmailChecks.class, TransactionEmailService.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ReadOnlyTransactionEmailChecksTest {

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private ReadOnlyTransactionEmailChecks checks;

    @Autowired
    private TransactionEmailService transactionEmailService;

    @Autowired
    private TransactionEmailRepository transactionEmailRepository;

    @BeforeEach
    void clearTestRows() {
        new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> transactionEmailRepository.deleteAllInBatch());
    }

    @Test
    void validatesMappingsFilteringRepeatedReadsAndOptionalValues() {
        TransactionTemplate writeTransaction = new TransactionTemplate(transactionManager);
        writeTransaction.executeWithoutResult(status -> {
            entityManager.persist(TransactionEmail.builder()
                    .id("verified-1")
                    .email(null)
                    .subject(null)
                    .timestamp(LocalDateTime.of(2026, 1, 2, 3, 4))
                    .amount(0.0)
                    .bank(null)
                    .description("private description")
                    .verified(true)
                    .verifiedBy(null)
                    .accepted(true)
                    .build());
            entityManager.persist(TransactionEmail.builder()
                    .id("unverified-1")
                    .email("private@example.test")
                    .subject("private subject")
                    .timestamp(null)
                    .amount(-1.0)
                    .bank("private bank")
                    .description(null)
                    .verified(false)
                    .verifiedBy(null)
                    .accepted(false)
                    .build());
            entityManager.persist(TransactionEmail.builder()
                    .id("unverified-2")
                    .email("private@example.test")
                    .subject("private subject")
                    .timestamp(LocalDateTime.of(2026, 1, 1, 3, 4))
                    .amount(2.5)
                    .bank("private bank")
                    .description("private description")
                    .verified(false)
                    .verifiedBy("private user")
                    .accepted(false)
                    .build());
            entityManager.flush();
        });

        TransactionTemplate readOnlyTransaction = new TransactionTemplate(transactionManager);
        readOnlyTransaction.setReadOnly(true);
        readOnlyTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        ReadOnlyIntegrationResult result = readOnlyTransaction.execute(status -> new ReadOnlyIntegrationResult(
                checks.runChecks(),
                transactionEmailService.getTransactions(true),
                transactionEmailService.getTransactions(false)
        ));

        assertThat(result.summary()).isEqualTo(new ReadOnlyTransactionEmailChecks.Summary(
                3, 1, 1, 1, 2, 1, 1, 1, 1,
                List.of(
                        new ReadOnlyTransactionEmailChecks.GroupResult("verified", true, 1),
                        new ReadOnlyTransactionEmailChecks.GroupResult("unverified", false, 2)
                )
        ));
        assertThat(result.verifiedTransactions()).extracting(TransactionEmailDTO::id).containsExactly("verified-1");
        assertThat(result.unverifiedTransactions()).extracting(TransactionEmailDTO::id)
                .containsExactly("unverified-2", "unverified-1");
    }

    @Test
    void emptyResultGroupsPass() {
        TransactionTemplate readOnlyTransaction = new TransactionTemplate(transactionManager);
        readOnlyTransaction.setReadOnly(true);
        readOnlyTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        ReadOnlyTransactionEmailChecks.Summary summary = readOnlyTransaction.execute(status -> checks.runChecks());

        assertThat(summary).isEqualTo(new ReadOnlyTransactionEmailChecks.Summary(
                0, 0, 0, 0, 0, 0, 0, 0, 0,
                List.of(
                        new ReadOnlyTransactionEmailChecks.GroupResult("verified", true, 0),
                        new ReadOnlyTransactionEmailChecks.GroupResult("unverified", false, 0)
                )
        ));
    }

    private record ReadOnlyIntegrationResult(
            ReadOnlyTransactionEmailChecks.Summary summary,
            List<TransactionEmailDTO> verifiedTransactions,
            List<TransactionEmailDTO> unverifiedTransactions
    ) {
    }
}