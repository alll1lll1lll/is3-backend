package ru.itmo.is2.dto.location;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class LocationRequest {
    @NotNull(message = "x is required")
    private Long x;

    @NotNull(message = "y is required")
    private Double y;

    @Pattern(regexp = "(?s).*\\S.*", message = "name must not be blank (use null instead)")
    @Size(max = 255, message = "location name must be at most 255 characters")
    private String name;

    private Integer version;
}
