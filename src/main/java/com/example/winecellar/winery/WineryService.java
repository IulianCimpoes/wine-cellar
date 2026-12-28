package com.example.winecellar.winery;

import com.example.winecellar.common.events.DomainEvent;
import com.example.winecellar.common.events.DomainEventPublisher;
import com.example.winecellar.common.events.KafkaEventPublisher;
import com.example.winecellar.common.events.WineryCreatedPayload;
import com.example.winecellar.common.exception.ConflictException;
import com.example.winecellar.common.exception.NotFoundException;
import com.example.winecellar.common.logging.RequestIdFilter;
import com.example.winecellar.wine.WineRepository;
import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.MDC;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

@Service
@Transactional
public class WineryService {

    private static final String CASE_INSENSITIVE_UNIQUE_CONSTRAINT = "UK_WINERY_NAME_COUNTRY_CI";

    private final WineryRepository wineryRepository;
    private final WineRepository wineRepository;
    private final DomainEventPublisher publisher;

    public WineryService(WineryRepository wineryRepository, WineRepository wineRepository, DomainEventPublisher publisher) {
        this.wineryRepository = wineryRepository;
        this.wineRepository = wineRepository;
        this.publisher = publisher;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    public Winery findById(Long id) {
        return wineryRepository.findById(id)
                               .orElseThrow(() -> new NotFoundException("Winery not found: " + id));
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
//    @Cacheable(cacheNames = "wineriesList")
    public List<Winery> findAll() {
        return wineryRepository.findAll();
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    public Page<Winery> findAllPaged(Pageable pageable) {
        return wineryRepository.findAll(pageable);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @CacheEvict(cacheNames = "wineriesList", allEntries = true)
    public Winery create(Winery winery) {
        if (wineryRepository.existsByNameIgnoreCaseAndCountryIgnoreCase(winery.getName(), winery.getCountry())) {
            throw new ConflictException("Winery already exists: " + winery.getName() + " (" + winery.getCountry() + ")");
        }
        Winery saved = saveWithDuplicateConflict(winery);

        String requestId = MDC.get(RequestIdFilter.MDC_KEY); // "requestId" :contentReference[oaicite:10]{index=10}
        DomainEvent<WineryCreatedPayload> event = new DomainEvent<>(
                UUID.randomUUID(),
                "WineryCreated",
                1,
                Instant.now(),
                requestId,
                new WineryCreatedPayload(saved.getId(), saved.getName(), saved.getCountry())
        );

        publisher.publish(saved.getId().toString(), event);

        return saved;
    }

    @PreAuthorize("hasRole('ADMIN')")
    @CacheEvict(cacheNames = "wineriesList", allEntries = true)
    public Winery update(Long id, WineryUpdateRequest request) {
        Winery winery = findById(id);

        if (!Objects.equals(winery.getVersion(), request.version())) {
            throw new ConflictException("Winery was updated by another transaction. Please refresh and retry.");
        }

        if (wineryRepository.existsByNameIgnoreCaseAndCountryIgnoreCaseAndIdNot(request.name(), request.country(), winery.getId())) {
            throw new ConflictException("Winery already exists: " + winery.getName() + " (" + winery.getCountry() + ")");
        }

        winery.setName(request.name());
        winery.setCountry(request.country());
        return saveWithDuplicateConflict(winery);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @CacheEvict(cacheNames = "wineriesList", allEntries = true)
    public Winery patch(Long id, WineryPatchRequest request) {
        Winery winery = findById(id);

        if (!Objects.equals(winery.getVersion(), request.version())) {
            throw new ConflictException("Winery was updated by another transaction. Please refresh and retry.");
        }

        String newName = request.name() != null ? request.name() : winery.getName();
        String newCountry = request.country() != null ? request.country() : winery.getCountry();

        if (wineryRepository.existsByNameIgnoreCaseAndCountryIgnoreCaseAndIdNot(newName, newCountry, id)) {
            throw new ConflictException("Winery already exists: " + newName + " (" + newCountry + ")");
        }

        winery.setName(newName);
        winery.setCountry(newCountry);
        return saveWithDuplicateConflict(winery);
    }

    private Winery saveWithDuplicateConflict(Winery winery) {
        try {
            return wineryRepository.saveAndFlush(winery);
        } catch (DataIntegrityViolationException ex) {
            if (isCaseInsensitiveUniqueViolation(ex)) {
                throw new ConflictException("Winery already exists: " + winery.getName() + " (" + winery.getCountry() + ")");
            }
            throw ex;
        }
    }

    private boolean isCaseInsensitiveUniqueViolation(DataIntegrityViolationException exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation) {
                String constraintName = violation.getConstraintName();
                if (constraintName != null && (CASE_INSENSITIVE_UNIQUE_CONSTRAINT.equalsIgnoreCase(constraintName)
                        || constraintName.toUpperCase(Locale.ROOT)
                                         .endsWith("." + CASE_INSENSITIVE_UNIQUE_CONSTRAINT))) {
                    return true;
                }
            }
        }
        return false;
    }


    @PreAuthorize("hasRole('ADMIN')")
    @CacheEvict(cacheNames = "wineriesList", allEntries = true)
    public void delete(Long id) {
        Winery winery = findById(id);

        long winesCount = wineRepository.countByWineryRef_Id(id);
        if (winesCount > 0) {
            throw new ConflictException("Cannot delete winery " + id + " because it has " + winesCount + " wines.");
        }

        wineryRepository.delete(winery);
    }

}
