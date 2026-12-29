package ru.itmo.is2.dto.route;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import ru.itmo.is2.dto.coordinates.CoordinatesRef;

@Getter
@Setter
@NoArgsConstructor
public class RouteBetweenRequest {
    @NotNull(message = "origin location is required")
    private Integer fromId;

    @NotNull(message = "destination location is required")
    private Integer toId;

    @NotBlank(message = "name must not be empty")
    @Size(max = 255, message = "name must be at most 255 characters")
    private String name;

    @NotNull(message = "coordinates are required")
    @Valid
    private CoordinatesRef coordinates;

    @NotNull(message = "distance is required")
    @Min(value = 2, message = "distance must be greater than 1")
    private Integer distance;

    @Positive(message = "rating must be greater than 0")
    private Float rating;
}
