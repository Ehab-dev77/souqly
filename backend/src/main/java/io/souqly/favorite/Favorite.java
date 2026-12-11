package io.souqly.favorite;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "favorites")
public class Favorite {

    @EmbeddedId
    private FavoriteId id;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected Favorite() {
    }

    public Favorite(Long userId, Long listingId) {
        this.id = new FavoriteId(userId, listingId);
        this.createdAt = Instant.now();
    }

    public FavoriteId getId() {
        return id;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
