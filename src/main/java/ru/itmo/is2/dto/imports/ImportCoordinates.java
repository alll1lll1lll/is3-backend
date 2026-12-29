package ru.itmo.is2.dto.imports;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import ru.itmo.is2.dto.coordinates.CoordinatesRef;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ImportCoordinates {
    @NotNull(message = "x is required")
    private Long x;

    @NotNull(message = "y is required")
    private Integer y;

    CoordinatesRef toRef() {
        CoordinatesRef ref = new CoordinatesRef();
        ref.setX(x);
        ref.setY(y);
        return ref;
    }
}
