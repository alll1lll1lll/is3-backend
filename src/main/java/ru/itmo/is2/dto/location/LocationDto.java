package ru.itmo.is2.dto.location;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class LocationDto {
    private Integer id;
    private long x;
    private double y;
    private String name;
    private String ownerUsername;
    private int version;
}
