package ru.itmo.is2.dto.imports;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import ru.itmo.is2.dto.route.RouteRequest;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ImportRecord {
    @NotBlank(message = "name must not be empty")
    @Size(max = 255, message = "name must be at most 255 characters")
    private String name;

    @NotNull(message = "coordinates are required")
    @Valid
    private ImportCoordinates coordinates;

    @Valid
    private ImportLocation from;

    @Valid
    private ImportLocation to;

    @NotNull(message = "distance is required")
    @Min(value = 2, message = "distance must be greater than 1")
    private Integer distance;

    @Positive(message = "rating must be greater than 0")
    private Float rating;

    public RouteRequest toRouteRequest() {
        return RouteRequest.builder()
                .name(name)
                .coordinates(coordinates.toRef())
                .from(from == null ? null : from.toRef())
                .to(to == null ? null : to.toRef())
                .distance(distance)
                .rating(rating)
                .build();
    }
}
