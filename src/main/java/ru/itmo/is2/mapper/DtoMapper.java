package ru.itmo.is2.mapper;

import ru.itmo.is2.dto.coordinates.CoordinatesDto;
import ru.itmo.is2.dto.imports.ImportOperationDto;
import ru.itmo.is2.dto.location.LocationDto;
import ru.itmo.is2.dto.route.RouteDto;
import ru.itmo.is2.dto.user.UserDto;
import ru.itmo.is2.model.AppUser;
import ru.itmo.is2.model.Coordinates;
import ru.itmo.is2.model.ImportOperation;
import ru.itmo.is2.model.Location;
import ru.itmo.is2.model.Route;

public final class DtoMapper {
    private DtoMapper() {
    }

    public static CoordinatesDto toDto(Coordinates coordinates) {
        if (coordinates == null) {
            return null;
        }
        return new CoordinatesDto(coordinates.getId(), coordinates.getX(), coordinates.getY(),
                ownerName(coordinates.getOwner()), coordinates.getVersion());
    }

    public static LocationDto toDto(Location location) {
        if (location == null) {
            return null;
        }
        return new LocationDto(location.getId(), location.getX(), location.getY(), location.getName(),
                ownerName(location.getOwner()), location.getVersion());
    }

    public static RouteDto toDto(Route route) {
        if (route == null) {
            return null;
        }
        return new RouteDto(
                route.getId(),
                route.getName(),
                toDto(route.getCoordinates()),
                route.getCreationDate(),
                toDto(route.getFrom()),
                toDto(route.getTo()),
                route.getDistance(),
                route.getRating(),
                ownerName(route.getOwner()),
                route.getVersion());
    }

    public static UserDto toDto(AppUser user) {
        return new UserDto(user.getId(), user.getUsername(), user.getRole(), user.getCreatedAt());
    }

    public static ImportOperationDto toDto(ImportOperation operation) {
        boolean fileAvailable = operation.getStatus() == ru.itmo.is2.model.ImportStatus.SUCCESS
                && operation.getStorageObjectKey() != null
                && !operation.getStorageObjectKey().isBlank();
        return new ImportOperationDto(
                operation.getId(),
                operation.getStatus(),
                ownerName(operation.getUser()),
                operation.getObjectsCount(),
                operation.getFileName(),
                operation.getFormat(),
                operation.getStartedAt(),
                operation.getFinishedAt(),
                operation.getErrorMessage(),
                operation.getStorageObjectKey(),
                operation.getFileSize(),
                fileAvailable);
    }

    private static String ownerName(AppUser owner) {
        return owner == null ? null : owner.getUsername();
    }
}
