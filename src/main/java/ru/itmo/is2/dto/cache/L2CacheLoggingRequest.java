package ru.itmo.is2.dto.cache;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class L2CacheLoggingRequest {
    @NotNull(message = "enabled flag is required")
    private Boolean enabled;
}
