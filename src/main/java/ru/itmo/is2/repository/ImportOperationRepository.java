package ru.itmo.is2.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import ru.itmo.is2.model.ImportOperation;

public interface ImportOperationRepository extends JpaRepository<ImportOperation, Integer> {
    Page<ImportOperation> findByUserId(Integer userId, Pageable pageable);
}
