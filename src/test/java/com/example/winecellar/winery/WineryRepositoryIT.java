package com.example.winecellar.winery;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class WineryRepositoryIT {

    @Autowired
    private WineryRepository wineryRepository;

    @Test
    void saveAndFlush_rejectsCaseInsensitiveDuplicate() {
        wineryRepository.saveAndFlush(Winery.builder()
                                             .name("Learning Test Winery")
                                             .country("Learning Land")
                                             .version(1L)
                                             .build());

        var caseVariant = Winery.builder()
                                .name("learning test winery")
                                .country("learning land")
                                .version(1L)
                                .build();

        assertThrows(DataIntegrityViolationException.class, () -> wineryRepository.saveAndFlush(caseVariant));
    }
}
