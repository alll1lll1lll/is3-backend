package ru.itmo.is2.imports;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.itmo.is2.dto.common.PageResponse;
import ru.itmo.is2.dto.imports.ImportOperationDto;
import ru.itmo.is2.event.ChangeNotifier;
import ru.itmo.is2.exception.ForbiddenException;
import ru.itmo.is2.exception.ResourceNotFoundException;
import ru.itmo.is2.mapper.DtoMapper;
import ru.itmo.is2.model.AppUser;
import ru.itmo.is2.model.ImportFormat;
import ru.itmo.is2.model.ImportOperation;
import ru.itmo.is2.model.Role;
import ru.itmo.is2.repository.ImportOperationRepository;
import ru.itmo.is2.security.user.CurrentUserService;
import static ru.itmo.is2.event.ChangeEvent.Action.CREATED;
import static ru.itmo.is2.event.ChangeEvent.Action.UPDATED;
import static ru.itmo.is2.event.ChangeEvent.EntityType.IMPORT;

@Service
@RequiredArgsConstructor
public class ImportHistoryService {
    private final ImportOperationRepository repository;
    private final CurrentUserService currentUser;
    private final ChangeNotifier notifier;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Integer start(AppUser user, String fileName, ImportFormat format) {
        ImportOperation operation = repository.saveAndFlush(new ImportOperation(user, fileName, format));
        notifier.notify(IMPORT, CREATED, operation.getId());
        return operation.getId();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public ImportOperation succeed(Integer id, int count, String storageObjectKey, String contentType, long fileSize) {
        ImportOperation operation = repository.findById(id).orElseThrow();
        operation.succeed(count, storageObjectKey, contentType, fileSize);
        repository.saveAndFlush(operation);
        notifier.notify(IMPORT, UPDATED, id);
        return operation;
    }

    @Transactional(readOnly = true)
    public ImportOperation getAuthorizedOperation(Integer id) {
        ImportOperation operation = repository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.importOperation(id));
        AppUser user = currentUser.get();
        if (user.getRole() != Role.ADMIN && !operation.getUser().getId().equals(user.getId())) {
            throw new ForbiddenException("You do not have access to import operation #" + id);
        }
        return operation;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void fail(Integer id, String message) {
        ImportOperation operation = repository.findById(id).orElseThrow();
        operation.fail(message);
        repository.saveAndFlush(operation);
        notifier.notify(IMPORT, UPDATED, id);
    }

    @Transactional(readOnly = true)
    public PageResponse<ImportOperationDto> findPage(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        AppUser user = currentUser.get();
        return PageResponse.of((user.getRole() == Role.ADMIN
                ? repository.findAll(pageable)
                : repository.findByUserId(user.getId(), pageable))
                .map(DtoMapper::toDto));
    }
}
