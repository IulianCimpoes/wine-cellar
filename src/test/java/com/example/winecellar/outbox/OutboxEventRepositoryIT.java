package com.example.winecellar.outbox;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class OutboxEventRepositoryIT {

    private static final int BATCH_SIZE = 50;
    private static final Instant NOW = Instant.parse("2026-12-29T10:00:00Z");

    @Autowired
    private OutboxEventRepository repository;

    @Test
    void findEligible_returnsAtMostOnePageInOccurredAtOrder() {
        List<OutboxEvent> events = IntStream.range(0, BATCH_SIZE + 1)
                                            .mapToObj(index -> OutboxEvent.newEvent(
                                                    "WineryCreated",
                                                    "Winery",
                                                    Integer.toString(index),
                                                    "{}",
                                                    null,
                                                    NOW.minusSeconds(BATCH_SIZE + 1L - index)
                                            ))
                                            .toList();
        repository.saveAll(events);
        repository.flush();

        List<OutboxEvent> firstBatch = repository.findEligible(NOW, PageRequest.of(0, BATCH_SIZE));

        assertThat(firstBatch).hasSize(BATCH_SIZE);
        assertThat(firstBatch).extracting(OutboxEvent::getOccurredAt).isSorted();
        assertThat(firstBatch.get(0).getOccurredAt()).isEqualTo(NOW.minusSeconds(BATCH_SIZE + 1L));

        firstBatch.forEach(event -> event.markSent(NOW));
        repository.flush();

        List<OutboxEvent> nextBatch = repository.findEligible(NOW, PageRequest.of(0, BATCH_SIZE));

        assertThat(nextBatch)
                .singleElement()
                .extracting(OutboxEvent::getId)
                .isEqualTo(events.get(BATCH_SIZE).getId());
    }
}
