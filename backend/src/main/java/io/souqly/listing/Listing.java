package io.souqly.listing;

import io.souqly.auth.User;
import io.souqly.catalog.Category;
import io.souqly.shared.error.ConflictException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "listings")
public class Listing {

    /** How long an advert stays visible before the expiry job retires it. */
    public static final Duration ACTIVE_PERIOD = Duration.ofDays(30);

    /** The most images one advert may carry. */
    public static final int MAX_IMAGES = 8;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Public identifier, safe to put in a URL or read out over the phone. */
    @Column(nullable = false, unique = true, length = 20)
    private String reference;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "seller_id", nullable = false)
    private User seller;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Column(nullable = false, length = 140)
    private String title;

    @Column(nullable = false, length = 4000)
    private String description;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Column(nullable = false, length = 3)
    private String currency = "EGP";

    @Column(nullable = false)
    private boolean negotiable;

    @Enumerated(EnumType.STRING)
    @Column(name = "item_condition", nullable = false, length = 20)
    private ItemCondition condition;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private Governorate governorate;

    @Column(length = 80)
    private String area;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ListingStatus status = ListingStatus.DRAFT;

    /**
     * Updated in batches from Redis rather than on every page view: incrementing this column
     * per request turns a popular advert into a single hot row that every viewer waits on.
     */
    @Column(name = "view_count", nullable = false)
    private long viewCount;

    @Column(name = "favorite_count", nullable = false)
    private int favoriteCount;

    @OneToMany(mappedBy = "listing", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    private List<ListingImage> images = new ArrayList<>();

    /**
     * The database-generated full-text vector, exposed so the search can reference it from the
     * Criteria API.
     *
     * <p>Mapped as a {@code @Formula} rather than a {@code @Column} on purpose. The column's type
     * is {@code tsvector}, which has no JPA equivalent, so a column mapping fails Hibernate's
     * schema validation ("found tsvector, expecting varchar"). A formula is read-only by nature —
     * which is correct here, since PostgreSQL recomputes the value on every write — and is left
     * out of validation entirely.
     */
    @org.hibernate.annotations.Formula("search_vector")
    private String searchVector;

    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    protected Listing() {
    }

    private Listing(String reference, User seller, Category category, String title,
                    String description, BigDecimal price, boolean negotiable,
                    ItemCondition condition, Governorate governorate, String area) {
        this.reference = reference;
        this.seller = seller;
        this.category = category;
        this.title = title;
        this.description = description;
        this.price = price;
        this.negotiable = negotiable;
        this.condition = condition;
        this.governorate = governorate;
        this.area = area;
        this.status = ListingStatus.DRAFT;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public static Listing draft(String reference, User seller, Category category, String title,
                                String description, BigDecimal price, boolean negotiable,
                                ItemCondition condition, Governorate governorate, String area) {
        return new Listing(reference, seller, category, title, description, price, negotiable,
                condition, governorate, area);
    }

    /** Makes the advert visible and sets the clock running on its 30 days. */
    public void publish() {
        transitionTo(ListingStatus.ACTIVE);
        Instant now = Instant.now();
        if (publishedAt == null) {
            publishedAt = now;
        }
        expiresAt = now.plus(ACTIVE_PERIOD);
    }

    /** Puts an expired advert back on the market for another full period. */
    public void renew() {
        if (status != ListingStatus.EXPIRED) {
            throw new ConflictException("NOT_EXPIRED", "Only an expired listing can be renewed");
        }
        publish();
    }

    public void markSold() {
        transitionTo(ListingStatus.SOLD);
    }

    public void remove() {
        transitionTo(ListingStatus.REMOVED);
    }

    public void expire() {
        transitionTo(ListingStatus.EXPIRED);
    }

    private void transitionTo(ListingStatus next) {
        if (status != next && !status.canTransitionTo(next)) {
            throw new ConflictException("ILLEGAL_TRANSITION",
                    "A listing cannot move from %s to %s".formatted(status, next));
        }
        this.status = next;
        touch();
    }

    public void edit(Category category, String title, String description, BigDecimal price,
                     boolean negotiable, ItemCondition condition, Governorate governorate,
                     String area) {
        if (status == ListingStatus.REMOVED || status == ListingStatus.SOLD) {
            throw new ConflictException("NOT_EDITABLE",
                    "A listing that is " + status + " can no longer be edited");
        }
        this.category = category;
        this.title = title;
        this.description = description;
        this.price = price;
        this.negotiable = negotiable;
        this.condition = condition;
        this.governorate = governorate;
        this.area = area;
        touch();
    }

    /**
     * Adds an image at the next free position.
     *
     * @throws ConflictException when the advert already holds {@link #MAX_IMAGES}
     */
    public ListingImage addImage(String storageKey, String thumbKey, String contentType,
                                 long sizeBytes, int width, int height) {
        ensureRoomForAnotherImage();
        int position = images.stream().mapToInt(ListingImage::getPosition).max().orElse(-1) + 1;
        ListingImage image = new ListingImage(this, storageKey, thumbKey, contentType,
                sizeBytes, width, height, position);
        images.add(image);
        touch();
        return image;
    }

    /**
     * Checked before an upload is written to disk as well as when the image is attached, so a
     * listing that is already full refuses the file without storing it first.
     *
     * @throws ConflictException when the advert already holds {@link #MAX_IMAGES}
     */
    public void ensureRoomForAnotherImage() {
        if (images.size() >= MAX_IMAGES) {
            throw new ConflictException("TOO_MANY_IMAGES",
                    "A listing may hold at most " + MAX_IMAGES + " images");
        }
    }

    /** @return the removed image, so its files can be deleted from storage. */
    public ListingImage removeImage(Long imageId) {
        ListingImage image = images.stream()
                .filter(candidate -> candidate.getId().equals(imageId))
                .findFirst()
                .orElseThrow(() -> new ConflictException("IMAGE_NOT_ON_LISTING",
                        "That image does not belong to this listing"));
        images.remove(image);
        touch();
        return image;
    }

    public void addViews(long delta) {
        if (delta > 0) {
            this.viewCount += delta;
        }
    }

    public void adjustFavoriteCount(int delta) {
        this.favoriteCount = Math.max(0, this.favoriteCount + delta);
    }

    public boolean isOwnedBy(Long userId) {
        return userId != null && seller.getId().equals(userId);
    }

    public boolean isPubliclyVisible() {
        return status.isPubliclyVisible();
    }

    private void touch() {
        this.updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public String getReference() {
        return reference;
    }

    public User getSeller() {
        return seller;
    }

    public Category getCategory() {
        return category;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public String getCurrency() {
        return currency;
    }

    public boolean isNegotiable() {
        return negotiable;
    }

    public ItemCondition getCondition() {
        return condition;
    }

    public Governorate getGovernorate() {
        return governorate;
    }

    public String getArea() {
        return area;
    }

    public ListingStatus getStatus() {
        return status;
    }

    public long getViewCount() {
        return viewCount;
    }

    public int getFavoriteCount() {
        return favoriteCount;
    }

    public List<ListingImage> getImages() {
        return List.copyOf(images);
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Long getVersion() {
        return version;
    }
}
