package ru.itmo.is2.exception;

public class VersionConflictException extends ApiException {
    public VersionConflictException(String message) {
        super(ErrorCode.VERSION_CONFLICT, message);
    }

    public static void check(String entity, Integer id, Integer expected, int actual) {
        if (expected == null) {
            throw new BadRequestException("Field 'version' is required to change " + entity + " #" + id);
        }
        if (expected != actual) {
            throw new VersionConflictException(entity + " #" + id + " was changed by another user"
                    + " (your version " + expected + ", current version " + actual + "). Reload it and try again");
        }
    }
}
