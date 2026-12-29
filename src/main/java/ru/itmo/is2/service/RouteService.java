package ru.itmo.is2.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.itmo.is2.dto.common.PageResponse;
import ru.itmo.is2.dto.route.RouteDto;
import ru.itmo.is2.dto.route.RouteRequest;
import ru.itmo.is2.event.ChangeNotifier;
import ru.itmo.is2.exception.ResourceNotFoundException;
import ru.itmo.is2.exception.UniquenessViolationException;
import ru.itmo.is2.exception.VersionConflictException;
import ru.itmo.is2.mapper.DtoMapper;
import ru.itmo.is2.model.Route;
import ru.itmo.is2.repository.RouteRepository;
import ru.itmo.is2.repository.RouteSpecifications;
import ru.itmo.is2.security.user.CurrentUserService;
import ru.itmo.is2.transaction.SerializableTransaction;
import static ru.itmo.is2.event.ChangeEvent.Action.CREATED;
import static ru.itmo.is2.event.ChangeEvent.Action.DELETED;
import static ru.itmo.is2.event.ChangeEvent.Action.UPDATED;
import static ru.itmo.is2.event.ChangeEvent.EntityType.ROUTE;

@Service
@Transactional
@RequiredArgsConstructor
public class RouteService {
    private final RouteRepository routeRepository;
    private final CoordinatesService coordinatesService;
    private final LocationService locationService;
    private final ChangeNotifier notifier;
    private final CurrentUserService currentUser;

    @Transactional(readOnly = true)
    public PageResponse<RouteDto> findPage(String name, String fromName, String toName, Pageable pageable) {
        return PageResponse.of(routeRepository
                .findAll(RouteSpecifications.filter(name, fromName, toName), pageable)
                .map(DtoMapper::toDto));
    }

    @Transactional(readOnly = true)
    public RouteDto findById(Integer id) {
        return DtoMapper.toDto(getExisting(id));
    }

    @SerializableTransaction
    public RouteDto create(RouteRequest request) {
        requireUniqueName(request.getName().trim(), null);
        Route route = new Route(currentUser.get());
        applyRequest(route, request);
        Route saved = routeRepository.saveAndFlush(route);
        notifier.notify(ROUTE, CREATED, saved.getId());
        return DtoMapper.toDto(saved);
    }

    @SerializableTransaction
    public RouteDto update(Integer id, RouteRequest request) {
        Route route = getOwned(id);
        VersionConflictException.check("Route", id, request.getVersion(), route.getVersion());
        requireUniqueName(request.getName().trim(), id);
        applyRequest(route, request);
        routeRepository.saveAndFlush(route);
        notifier.notify(ROUTE, UPDATED, id);
        return DtoMapper.toDto(route);
    }

    public void delete(Integer id, int version) {
        Route route = getOwned(id);
        VersionConflictException.check("Route", id, version, route.getVersion());
        routeRepository.delete(route);
        routeRepository.flush();
        notifier.notify(ROUTE, DELETED, id);
    }

    private void requireUniqueName(String name, Integer id) {
        boolean taken = id == null
                ? routeRepository.existsByNameIgnoreCase(name)
                : routeRepository.existsByNameIgnoreCaseAndIdNot(name, id);
        if (taken) {
            throw UniquenessViolationException.routeName(name);
        }
    }

    private Route getExisting(Integer id) {
        return routeRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.route(id));
    }

    private Route getOwned(Integer id) {
        Route route = getExisting(id);
        currentUser.checkOwner(route.getOwner(), "Route", id);
        return route;
    }

    private void applyRequest(Route route, RouteRequest request) {
        route.setName(request.getName().trim());
        route.setCoordinates(coordinatesService.resolve(request.getCoordinates()));
        route.setFrom(locationService.resolve(request.getFrom()));
        route.setTo(locationService.resolve(request.getTo()));
        route.setDistance(request.getDistance());
        route.setRating(request.getRating());
    }
}
