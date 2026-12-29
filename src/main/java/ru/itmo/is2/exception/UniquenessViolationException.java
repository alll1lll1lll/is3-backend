package ru.itmo.is2.exception;

public class UniquenessViolationException extends ApiException {
    private UniquenessViolationException(String message) {
        super(ErrorCode.UNIQUENESS_VIOLATION, message);
    }

    public static UniquenessViolationException routeName(String name) {
        return new UniquenessViolationException("Route with name '" + name + "' already exists");
    }

    public static UniquenessViolationException locationName(String name) {
        return new UniquenessViolationException("Location with name '" + name + "' already exists");
    }
}
