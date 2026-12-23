package com.example.winecellar.wine;

import com.example.winecellar.common.exception.BadRequestException;
import com.example.winecellar.winery.WineryService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Locale;
import java.util.Set;

@RestController
@RequestMapping("/api/wines")
public class WineController {

    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("name", "country", "wineYear", "price", "id");

    private final WineService wineService;
    private final WineMapper wineMapper;
    private final WineryService wineryService;

    public WineController(WineService wineService, WineMapper wineMapper, WineryService wineryService) {
        this.wineService = wineService;
        this.wineMapper = wineMapper;
        this.wineryService = wineryService;
    }

    @GetMapping
    public List<WineResponse> getAll(@RequestParam(name = "country", required = false) String country) {
        if (country == null || country.isBlank()) {
            return wineMapper.toResponseList(wineService.findAllWithWinery());
        } else {
            return wineMapper.toResponseList(wineService.findByCountryWithWinery(country));
        }
    }

    @GetMapping("/paged")
    public Page<WineResponse> getPaged(@RequestParam(defaultValue = "0") int page,
                                       @RequestParam(defaultValue = "5") int size,
                                       @RequestParam(defaultValue = "name") String sort,
                                       @RequestParam(defaultValue = "asc") String direction) {
        if (page < 0) {
            throw new BadRequestException("page must be greater than or equal to 0");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException("size must be between 1 and " + MAX_PAGE_SIZE);
        }
        if (!ALLOWED_SORT_FIELDS.contains(sort)) {
            throw new BadRequestException("sort must be one of: name, country, wineYear, price, id");
        }

        Sort.Direction sortDirection = switch (direction.toLowerCase(Locale.ROOT)) {
            case "asc" -> Sort.Direction.ASC;
            case "desc" -> Sort.Direction.DESC;
            default -> throw new BadRequestException("direction must be 'asc' or 'desc'");
        };

        Pageable pageable = PageRequest.of(page, size, Sort.by(sortDirection, sort));
        return wineService.findAllPaged(pageable)
                          .map(wineMapper::toResponse);
    }

    @PostMapping
    public WineResponse create(@Valid @RequestBody WineCreateRequest request) {
        var winery = wineryService.findById(request.wineryId());
        var saved = wineService.create(wineMapper.toEntity(request, winery));
        return wineMapper.toResponse(saved);
    }

    @GetMapping("/{id}")
    public WineResponse getById(@PathVariable Long id) {
        return wineMapper.toResponse(wineService.findById(id));
    }

    @PutMapping("/{id}")
    public WineResponse update(@PathVariable Long id,
                               @Valid @RequestBody WineUpdateRequest request) {
        return wineMapper.toResponse(wineService.update(id, request));
    }

    @PatchMapping("/{id}")
    public WineResponse patch(@PathVariable Long id,
                              @Valid @RequestBody WinePatchRequest request) {
        return wineMapper.toResponse(wineService.patch(id, request));
    }


    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        wineService.delete(id);
    }


}
