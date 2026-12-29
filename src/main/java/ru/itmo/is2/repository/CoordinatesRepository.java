package ru.itmo.is2.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.itmo.is2.model.Coordinates;

public interface CoordinatesRepository extends JpaRepository<Coordinates, Integer> {
}
