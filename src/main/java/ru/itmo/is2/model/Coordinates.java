package ru.itmo.is2.model;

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
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Cacheable(true)
@Table(name = "is2_coordinates")
@Getter
@Setter
@NoArgsConstructor
public class Coordinates {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Integer id;

    @Column(name = "x", nullable = false)
    private long x;

    @Column(name = "y", nullable = false)
    private int y;

    @Version
    @Column(name = "version", nullable = false)
    @Setter(AccessLevel.NONE)
    private int version;

    @ManyToOne(optional = false, fetch = FetchType.EAGER)
    @JoinFetch(JoinFetchType.OUTER)
    @JoinColumn(name = "owner_id", nullable = false, updatable = false)
    @Setter(AccessLevel.NONE)
    private AppUser owner;

    public Coordinates(long x, int y, AppUser owner) {
        this.x = x;
        this.y = y;
        this.owner = owner;
    }
}
