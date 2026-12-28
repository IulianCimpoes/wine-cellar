package com.example.winecellar.wine;


import com.example.winecellar.common.exception.ConflictException;
import com.example.winecellar.common.exception.NotFoundException;
import com.example.winecellar.winery.Winery;
import com.example.winecellar.winery.WineryRepository;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

@Service
@Transactional
public class WineService {

    private static final String CASE_INSENSITIVE_UNIQUE_CONSTRAINT = "UK_WINE_NAME_YEAR_WINERY_CI";

    private final WineRepository wineRepository;
    private final WineryRepository wineryRepository;

    public WineService(WineRepository wineRepository, WineryRepository wineryRepository) {
        this.wineRepository = wineRepository;
        this.wineryRepository = wineryRepository;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    public List<Wine> findAll() {
        return wineRepository.findAll();
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    public Page<Wine> findAllPaged(Pageable pageable) {
        return wineRepository.findAll(pageable);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    public Wine findById(Long id) {
        return wineRepository.findById(id)
                             .orElseThrow(() -> new NotFoundException("Wine not found: " + id));
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    public Page<Wine> findByWineryIdPaged(Long wineryId, Pageable pageable) {
        return wineRepository.findByWineryRef_Id(wineryId, pageable);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    public List<Wine> findByCountry(String country) {
        return wineRepository.findByCountryIgnoreCase(country);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    public List<Wine> findAllWithWinery() {
        return wineRepository.findAllWithWinery();
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    public List<Wine> findByCountryWithWinery(String country) {
        return wineRepository.findByCountryWithWinery(country);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    public List<Wine> findByWineryId(Long wineryId) {
        return wineRepository.findByWineryRef_Id(wineryId);
    }

    @PreAuthorize("hasRole('ADMIN')")
    public Wine create(Wine wine) {
        if (wineRepository.existsByNameIgnoreCaseAndWineYearAndWineryRef_Id(wine.getName(), wine.getWineYear(), wine.getWineryRef()
                                                                                                                    .getId())) {
            throw new ConflictException("Wine already exists: " + wine.getName() + " (" + wine.getWineYear() + ") for winery " + wine.getWineryRef()
                                                                                                                                     .getId());
        }

        return saveWithDuplicateConflict(wine);
    }

    @PreAuthorize("hasRole('ADMIN')")
    public Wine update(Long id, WineUpdateRequest request) {

        Wine wine = findById(id);
        Winery winery = wineryRepository.findById(request.wineryId())
                                        .orElseThrow(() -> new NotFoundException("Winery not found: " + request.wineryId()));

        if (!Objects.equals(wine.getVersion(), request.version())) {
            throw new ConflictException("Wine was updated by another transaction. Please refresh and retry.");
        }

        if (wineRepository.existsByNameIgnoreCaseAndWineYearAndWineryRef_IdAndIdNot(request.name(), request.wineYear(), request.wineryId(), id)) {
            throw new ConflictException("Wine already exists: " + request.name() + " (" + request.wineYear() + ") for winery " + request.wineryId());
        }

        wine.setName(request.name());
        wine.setCountry(request.country());
        wine.setWineryRef(winery);
        wine.setWineYear(request.wineYear());
        wine.setPrice(request.price());
        return saveWithDuplicateConflict(wine);
    }

    @PreAuthorize("hasRole('ADMIN')")
    public Wine patch(Long id, WinePatchRequest request) {
        Wine wine = findById(id);

        if (!Objects.equals(wine.getVersion(), request.version())) {
            throw new ConflictException("Wine was updated by another transaction. Please refresh and retry.");
        }

        Winery winery = wine.getWineryRef();
        if (request.wineryId() != null && !Objects.equals(winery.getId(), request.wineryId())) {
            winery = wineryRepository.findById(request.wineryId()).orElseThrow(() -> new NotFoundException("Winery not found: " + request.wineryId()));
        }

        String newName = request.name() != null ? request.name() : wine.getName();
        int newYear = request.wineYear() != null ? request.wineYear() : wine.getWineYear();

        if (wineRepository.existsByNameIgnoreCaseAndWineYearAndWineryRef_IdAndIdNot(
                newName, newYear, winery.getId(), id)) {
            throw new ConflictException("Wine already exists: " + newName + " (" + newYear + ") for winery " + winery.getId());
        }

        wine.setName(newName);
        wine.setWineYear(newYear);

        if (request.price() != null) {
            wine.setPrice(request.price());
        }
        if (request.country() != null) {
            wine.setCountry(request.country());
        }
        if (request.wineryId() != null) {
            wine.setWineryRef(winery);
        }

        return saveWithDuplicateConflict(wine);
    }

    private Wine saveWithDuplicateConflict(Wine wine) {
        try {
            return wineRepository.saveAndFlush(wine);
        } catch (DataIntegrityViolationException ex) {
            if (isCaseInsensitiveUniqueViolation(ex)) {
                throw new ConflictException("Wine already exists: " + wine.getName() + " (" + wine.getWineYear() + ") for winery " + wine.getWineryRef()
                                                                                                                                .getId());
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
    public void delete(Long id) {
        findById(id);
        wineRepository.deleteById(id);
    }

}
