package com.alok.home.email.controller.impl;

import com.alok.home.email.parser.dto.TransactionEmailDTO;
import com.alok.home.email.service.TransactionEmailService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import java.time.LocalDateTime;
import java.util.List;

import static java.util.Collections.emptyList;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransactionEmailControllerImplTest {

    @Mock
    private TransactionEmailService transactionEmailService;

    @InjectMocks
    private TransactionEmailControllerImpl controller;

    @Test
    void getTransactions_returnsBodyAndStatus() {
        TransactionEmailDTO dto = new TransactionEmailDTO("id1", "HDFC", "desc", 100.0, false, null, false, LocalDateTime.now());
        List<TransactionEmailDTO> expected = List.of(dto);

        when(transactionEmailService.getTransactions(Boolean.TRUE)).thenReturn(expected);

        ResponseEntity<List<TransactionEmailDTO>> resp = controller.getTransactions(Boolean.TRUE);

        assertTrue(resp.getStatusCode().is2xxSuccessful());
        assertEquals(expected, resp.getBody());
        verify(transactionEmailService, times(1)).getTransactions(Boolean.TRUE);
    }

    @Test
    void getTransactions_forwardsNullParameter() {
        when(transactionEmailService.getTransactions(null)).thenReturn(emptyList());

        ResponseEntity<List<TransactionEmailDTO>> resp = controller.getTransactions(null);

        assertTrue(resp.getStatusCode().is2xxSuccessful());
        assertNotNull(resp.getBody());
        assertEquals(0, resp.getBody().size());
        verify(transactionEmailService).getTransactions(null);
    }

    @Test
    void updateTransaction_invokesServiceAndReturnsOk() {
        TransactionEmailDTO dto = new TransactionEmailDTO("id2", "AXIS", "purchase", 250.5, true, "admin", true, LocalDateTime.now());

        ResponseEntity<Void> resp = controller.updateTransaction("id2", dto);

        assertTrue(resp.getStatusCode().is2xxSuccessful());
        assertNull(resp.getBody());
        verify(transactionEmailService).updateTransactionVerified("id2", dto);
    }

    @Test
    void updateTransaction_propagatesExceptionFromService() {
        TransactionEmailDTO dto = new TransactionEmailDTO("id3", "SB", "refund", 50.0, false, null, false, LocalDateTime.now());

        doThrow(new IllegalArgumentException("bad id")).when(transactionEmailService).updateTransactionVerified("bad-id", dto);

        assertThrows(IllegalArgumentException.class, () -> controller.updateTransaction("bad-id", dto));
        verify(transactionEmailService).updateTransactionVerified("bad-id", dto);
    }
}

