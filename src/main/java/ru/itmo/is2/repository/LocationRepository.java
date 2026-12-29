package ru.itmo.is2.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.itmo.is2.model.Location;

public interface LocationRepository extends JpaRepository<Location, Integer> {
    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Integer id);
}
