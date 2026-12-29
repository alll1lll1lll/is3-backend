package ru.itmo.is2.exception;

public class ResourceNotFoundException extends ApiException {
    private ResourceNotFoundException(String message) {
        super(ErrorCode.NOT_FOUND, message);
    }

    public static ResourceNotFoundException route(Integer id) {
        return new ResourceNotFoundException("Route #" + id + " not found");
    }

    public static ResourceNotFoundException location(Integer id) {
        return new ResourceNotFoundException("Location #" + id + " not found");
    }

    public static ResourceNotFoundException coordinates(Integer id) {
        return new ResourceNotFoundException("Coordinates #" + id + " not found");
    }

    public static ResourceNotFoundException user(String username) {
        return new ResourceNotFoundException("User '" + username + "' not found");
    }

    public static ResourceNotFoundException importOperation(Integer id) {
        return new ResourceNotFoundException("Import operation #" + id + " not found");
    }

    public static ResourceNotFoundException importFile(Integer id) {
        return new ResourceNotFoundException("No stored file is available for import operation #" + id);
    }

    public static ResourceNotFoundException of(String message) {
        return new ResourceNotFoundException(message);
    }
}
