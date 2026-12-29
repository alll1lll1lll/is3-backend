package ru.itmo.is2.exception;

public class TransactionConflictException extends ApiException {
    public TransactionConflictException() {
        super(ErrorCode.TRANSACTION_CONFLICT,
                "The data was changed by a concurrent request, the operation was not applied. Try again");
    }
}
