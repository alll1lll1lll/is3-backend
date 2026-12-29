package ru.itmo.is2.model;

import java.util.Comparator;

import org.eclipse.persistence.annotations.JoinFetch;
import org.eclipse.persistence.annotations.JoinFetchType;

import jakarta.persistence.Cacheable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import jakarta.validation.constraints.Pattern;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Cacheable(true)
@Table(name = "is2_location")
@Getter
@Setter
@NoArgsConstructor
public class Location implements Comparable<Location> {
    public static final Comparator<Location> NATURAL_ORDER = Comparator
            .comparingLong(Location::getX)
            .thenComparingDouble(Location::getY)
            .thenComparing(Location::getName, Comparator.nullsFirst(Comparator.naturalOrder()));

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Integer id;

    @Column(name = "x", nullable = false)
    private long x;

    @Column(name = "y", nullable = false)
    private double y;

    @Pattern(regexp = "(?s).*\\S.*", message = "location name must not be empty")
    @Column(name = "name")
    private String name;

    @Version
    @Column(name = "version", nullable = false)
    @Setter(AccessLevel.NONE)
    private int version;

    @ManyToOne(optional = false, fetch = FetchType.EAGER)
    @JoinFetch(JoinFetchType.OUTER)
    @JoinColumn(name = "owner_id", nullable = false, updatable = false)
    @Setter(AccessLevel.NONE)
    private AppUser owner;

    public Location(long x, double y, String name, AppUser owner) {
        this.x = x;
        this.y = y;
        this.name = name;
        this.owner = owner;
    }

    @Override
    public int compareTo(Location other) {
        return NATURAL_ORDER.compare(this, other);
    }
}
