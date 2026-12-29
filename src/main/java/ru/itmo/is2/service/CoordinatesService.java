package ru.itmo.is2.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.itmo.is2.dto.coordinates.CoordinatesDto;
import ru.itmo.is2.dto.coordinates.CoordinatesRef;
import ru.itmo.is2.dto.coordinates.CoordinatesRequest;
import ru.itmo.is2.event.ChangeNotifier;
import ru.itmo.is2.exception.ResourceInUseException;
import ru.itmo.is2.exception.ResourceNotFoundException;
import ru.itmo.is2.exception.VersionConflictException;
import ru.itmo.is2.mapper.DtoMapper;
import ru.itmo.is2.model.Coordinates;
import ru.itmo.is2.repository.CoordinatesRepository;
import ru.itmo.is2.repository.RouteRepository;
import ru.itmo.is2.security.user.CurrentUserService;
import static ru.itmo.is2.event.ChangeEvent.Action.CREATED;
import static ru.itmo.is2.event.ChangeEvent.Action.DELETED;
import static ru.itmo.is2.event.ChangeEvent.Action.UPDATED;
import static ru.itmo.is2.event.ChangeEvent.EntityType.COORDINATES;

@Service
@Transactional
@RequiredArgsConstructor
public class CoordinatesService {
    private final CoordinatesRepository coordinatesRepository;
    private final RouteRepository routeRepository;
    private final ChangeNotifier notifier;
    private final CurrentUserService currentUser;

    @Transactional(readOnly = true)
    public List<CoordinatesDto> findAll() {
        return coordinatesRepository.findAll(Sort.by("id")).stream()
                .map(DtoMapper::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public CoordinatesDto findById(Integer id) {
        return DtoMapper.toDto(getExisting(id));
    }

    public CoordinatesDto create(CoordinatesRequest request) {
        return DtoMapper.toDto(createEntity(request.getX(), request.getY()));
    }

    public CoordinatesDto update(Integer id, CoordinatesRequest request) {
        Coordinates coordinates = getOwned(id);
        VersionConflictException.check("Coordinates", id, request.getVersion(), coordinates.getVersion());
        coordinates.setX(request.getX());
        coordinates.setY(request.getY());
        coordinatesRepository.saveAndFlush(coordinates);
        notifier.notify(COORDINATES, UPDATED, id);
        return DtoMapper.toDto(coordinates);
    }

    public void delete(Integer id, int version) {
        Coordinates coordinates = getOwned(id);
        VersionConflictException.check("Coordinates", id, version, coordinates.getVersion());
        if (routeRepository.existsByCoordinatesId(id)) {
            throw ResourceInUseException.coordinates(id);
        }
        coordinatesRepository.delete(coordinates);
        coordinatesRepository.flush();
        notifier.notify(COORDINATES, DELETED, id);
    }

    Coordinates resolve(CoordinatesRef ref) {
        return ref.getId() != null
                ? getExisting(ref.getId())
                : createEntity(ref.getX(), ref.getY());
    }

    private Coordinates getExisting(Integer id) {
        return coordinatesRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.coordinates(id));
    }

    private Coordinates getOwned(Integer id) {
        Coordinates coordinates = getExisting(id);
        currentUser.checkOwner(coordinates.getOwner(), "Coordinates", id);
        return coordinates;
    }

    private Coordinates createEntity(long x, int y) {
        Coordinates coordinates = coordinatesRepository.saveAndFlush(new Coordinates(x, y, currentUser.get()));
        notifier.notify(COORDINATES, CREATED, coordinates.getId());
        return coordinates;
    }
}
