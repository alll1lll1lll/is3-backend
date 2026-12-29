package ru.itmo.is2.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.itmo.is2.dto.location.LocationDto;
import ru.itmo.is2.dto.location.LocationRef;
import ru.itmo.is2.dto.location.LocationRequest;
import ru.itmo.is2.event.ChangeNotifier;
import ru.itmo.is2.exception.ResourceInUseException;
import ru.itmo.is2.exception.ResourceNotFoundException;
import ru.itmo.is2.exception.UniquenessViolationException;
import ru.itmo.is2.exception.VersionConflictException;
import ru.itmo.is2.mapper.DtoMapper;
import ru.itmo.is2.model.Location;
import ru.itmo.is2.repository.LocationRepository;
import ru.itmo.is2.repository.RouteRepository;
import ru.itmo.is2.security.user.CurrentUserService;
import ru.itmo.is2.transaction.SerializableTransaction;
import static ru.itmo.is2.event.ChangeEvent.Action.CREATED;
import static ru.itmo.is2.event.ChangeEvent.Action.DELETED;
import static ru.itmo.is2.event.ChangeEvent.Action.UPDATED;
import static ru.itmo.is2.event.ChangeEvent.EntityType.LOCATION;

@Service
@Transactional
@RequiredArgsConstructor
public class LocationService {
    private final LocationRepository locationRepository;
    private final RouteRepository routeRepository;
    private final ChangeNotifier notifier;
    private final CurrentUserService currentUser;

    @Transactional(readOnly = true)
    public List<LocationDto> findAll() {
        return locationRepository.findAll(Sort.by("id")).stream()
                .map(DtoMapper::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public LocationDto findById(Integer id) {
        return DtoMapper.toDto(getExisting(id));
    }

    @SerializableTransaction
    public LocationDto create(LocationRequest request) {
        return DtoMapper.toDto(createEntity(request.getX(), request.getY(), request.getName()));
    }

    @SerializableTransaction
    public LocationDto update(Integer id, LocationRequest request) {
        Location location = getOwned(id);
        VersionConflictException.check("Location", id, request.getVersion(), location.getVersion());
        String name = trim(request.getName());
        requireUniqueName(name, id);
        location.setX(request.getX());
        location.setY(request.getY());
        location.setName(name);
        locationRepository.saveAndFlush(location);
        notifier.notify(LOCATION, UPDATED, id);
        return DtoMapper.toDto(location);
    }

    public void delete(Integer id, int version) {
        Location location = getOwned(id);
        VersionConflictException.check("Location", id, version, location.getVersion());
        if (routeRepository.isLocationUsed(id)) {
            throw ResourceInUseException.location(id);
        }
        locationRepository.delete(location);
        locationRepository.flush();
        notifier.notify(LOCATION, DELETED, id);
    }

    Location resolve(LocationRef ref) {
        if (ref == null) {
            return null;
        }
        return ref.getId() != null
                ? getExisting(ref.getId())
                : createEntity(ref.getX(), ref.getY(), ref.getName());
    }

    Location getExisting(Integer id) {
        return locationRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.location(id));
    }

    private Location getOwned(Integer id) {
        Location location = getExisting(id);
        currentUser.checkOwner(location.getOwner(), "Location", id);
        return location;
    }

    private Location createEntity(long x, double y, String rawName) {
        String name = trim(rawName);
        requireUniqueName(name, null);
        Location location = locationRepository.saveAndFlush(new Location(x, y, name, currentUser.get()));
        notifier.notify(LOCATION, CREATED, location.getId());
        return location;
    }

    private void requireUniqueName(String name, Integer id) {
        if (name == null) {
            return;
        }
        boolean taken = id == null
                ? locationRepository.existsByNameIgnoreCase(name)
                : locationRepository.existsByNameIgnoreCaseAndIdNot(name, id);
        if (taken) {
            throw UniquenessViolationException.locationName(name);
        }
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }
}
