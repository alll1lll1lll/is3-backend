package ru.itmo.is2.event;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class ChangeEvent {
    public enum EntityType { ROUTE, LOCATION, COORDINATES, IMPORT }

    public enum Action { CREATED, UPDATED, DELETED }

    private EntityType entity;
    private Action action;
    private Integer id;
}
