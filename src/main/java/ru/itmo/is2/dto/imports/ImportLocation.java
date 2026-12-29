package ru.itmo.is2.dto.imports;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import ru.itmo.is2.dto.location.LocationRef;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ImportLocation {
    @NotNull(message = "x is required")
    private Long x;

    @NotNull(message = "y is required")
    private Double y;

    @Pattern(regexp = "(?s).*\\S.*", message = "location name must not be empty")
    @Size(max = 255, message = "location name must be at most 255 characters")
    private String name;

    LocationRef toRef() {
        LocationRef ref = new LocationRef();
        ref.setX(x);
        ref.setY(y);
        ref.setName(name);
        return ref;
    }
}
