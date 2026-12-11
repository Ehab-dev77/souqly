package io.souqly.demo;

import io.souqly.auth.AuthService;
import io.souqly.auth.UserRepository;
import io.souqly.auth.dto.AuthResponse;
import io.souqly.auth.dto.RegisterRequest;
import io.souqly.listing.Governorate;
import io.souqly.listing.ItemCondition;
import io.souqly.listing.Listing;
import io.souqly.listing.ListingRepository;
import io.souqly.listing.ListingService;
import io.souqly.listing.dto.CreateListingRequest;
import io.souqly.media.ImageStorageService;
import io.souqly.media.StoredImage;
import io.souqly.shared.security.AuthenticatedUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.List;

/**
 * Fills an empty install with sample sellers and adverts, so a fresh deployment or a reviewer's
 * {@code docker compose up} opens on a catalogue that can be searched and filtered, not on an
 * empty page.
 *
 * <p>Off unless {@code souqly.demo.enabled} is true. It goes through the same services as a real
 * seller — registration, the posting rules, image validation and thumbnails, publishing — so the
 * sample data can never be in a state the application itself would not produce. It does nothing
 * once the first sample seller exists, so restarting never duplicates it.
 */
@Component
@ConditionalOnProperty(name = "souqly.demo.enabled", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    /** Shared by every sample seller and printed in the README, so anyone can sign in as one. */
    public static final String DEMO_PASSWORD = "DemoPass123";

    private final AuthService auth;
    private final UserRepository users;
    private final ListingService listingService;
    private final ListingRepository listings;
    private final ImageStorageService storage;
    private final TransactionTemplate transaction;

    public DemoDataSeeder(AuthService auth,
                          UserRepository users,
                          ListingService listingService,
                          ListingRepository listings,
                          ImageStorageService storage,
                          TransactionTemplate transaction) {
        this.auth = auth;
        this.users = users;
        this.listingService = listingService;
        this.listings = listings;
        this.storage = storage;
        this.transaction = transaction;
    }

    @Override
    public void run(ApplicationArguments args) {
        int created = seed();
        if (created > 0) {
            log.info("Demo data: created {} sample listings. Sign in as {} / {}",
                    created, DemoCatalogue.SELLERS.get(0).email(), DEMO_PASSWORD);
        }
    }

    /** @return how many listings were created: 0 when the sample data is already there */
    public int seed() {
        if (users.existsByEmailIgnoreCase(DemoCatalogue.SELLERS.get(0).email())) {
            return 0;
        }
        int created = 0;
        int imageSeed = 0;
        for (DemoCatalogue.Seller seller : DemoCatalogue.SELLERS) {
            AuthResponse.Account account = auth.register(new RegisterRequest(
                    seller.email(), DEMO_PASSWORD, seller.displayName(), seller.phone())).account();
            AuthenticatedUser actor = new AuthenticatedUser(
                    account.id(), account.email(), account.displayName(), account.role());

            for (DemoCatalogue.Advert advert : seller.adverts()) {
                publish(actor, advert, imageSeed);
                imageSeed += advert.photos();
                created++;
            }
        }
        return created;
    }

    private void publish(AuthenticatedUser actor, DemoCatalogue.Advert advert, int imageSeed) {
        String reference = listingService.create(actor.id(), new CreateListingRequest(
                advert.categorySlug(), advert.title(), advert.description(),
                new BigDecimal(advert.price()), advert.negotiable(), advert.condition(),
                advert.governorate(), advert.area())).reference();

        for (int i = 0; i < advert.photos(); i++) {
            byte[] photo = DemoImages.photo(advert.categorySlug(), imageSeed + i);
            transaction.executeWithoutResult(status -> {
                Listing listing = listingService.requireManageable(reference, actor);
                StoredImage stored = storage.store(photo);
                listing.addImage(stored.storageKey(), stored.thumbKey(), stored.contentType(),
                        stored.sizeBytes(), stored.width(), stored.height());
                listings.save(listing);
            });
        }
        listingService.publish(reference, actor);
    }

    /** Kept apart so the sample content reads as a list, not as code. */
    static final class DemoCatalogue {

        record Advert(String categorySlug, String title, String description, String price,
                      boolean negotiable, ItemCondition condition, Governorate governorate,
                      String area, int photos) {
        }

        record Seller(String email, String displayName, String phone, List<Advert> adverts) {
        }

        // Four adverts each: the daily posting limit applies to sample sellers too.
        static final List<Seller> SELLERS = List.of(
                new Seller("mona@demo.souqly.local", "Mona Adel", "01012345671", List.of(
                        new Advert("mobiles", "iPhone 14 Pro 256GB, battery 89%",
                                "Space black, always used with a case and screen protector. Box, "
                                        + "cable and receipt included. No repairs, Face ID works.",
                                "38000", true, ItemCondition.USED_LIKE_NEW, Governorate.CAIRO,
                                "Nasr City", 2),
                        new Advert("laptops", "MacBook Air M2 13-inch 8GB / 256GB",
                                "Midnight colour, 112 battery cycles. Bought in Dubai, keyboard "
                                        + "is English and Arabic. Light scratches on the lid.",
                                "42000", false, ItemCondition.USED_GOOD, Governorate.CAIRO,
                                "Maadi", 2),
                        new Advert("furniture", "كنبة ركنة مودرن 3 قطع",
                                "ركنة قماش رمادي حالتها ممتازة، مقاس 3 × 2.2 متر. البيع بسبب "
                                        + "تغيير الديكور، والاستلام من البيت.",
                                "18500", true, ItemCondition.USED_GOOD, Governorate.CAIRO,
                                "Heliopolis", 1),
                        new Advert("tv-audio", "Samsung 55 inch 4K Smart TV",
                                "Crystal UHD model from 2024, wall mount included. Picture is "
                                        + "perfect, remote and original stand in the box.",
                                "16000", true, ItemCondition.USED_LIKE_NEW, Governorate.GIZA,
                                "Dokki", 1))),
                new Seller("karim@demo.souqly.local", "Karim Fawzy", "01112345672", List.of(
                        new Advert("cars", "Hyundai Elantra 2020 automatic, 86,000 km",
                                "First owner, serviced at the agency, all papers ready. Original "
                                        + "paint except the rear bumper. Licence valid to 2027.",
                                "780000", true, ItemCondition.USED_GOOD, Governorate.ALEXANDRIA,
                                "Smouha", 3),
                        new Advert("motorcycles", "Honda PCX 160 scooter 2023",
                                "Only 4,000 km, ABS model, garage kept. Selling because I moved "
                                        + "closer to work. Helmet included.",
                                "115000", false, ItemCondition.USED_LIKE_NEW,
                                Governorate.ALEXANDRIA, "Sidi Gaber", 2),
                        new Advert("apartments", "شقة 140 متر للبيع قريبة من البحر",
                                "الدور الخامس بأسانسير، 3 غرف وحمامين، تشطيب سوبر لوكس. على بعد "
                                        + "خمس دقائق من الكورنيش، والعقد مسجل.",
                                "3200000", true, ItemCondition.USED_GOOD, Governorate.ALEXANDRIA,
                                "Miami", 3),
                        new Advert("appliances", "غسالة توشيبا 8 كيلو فوق أوتوماتيك",
                                "شغالة بدون أي مشاكل، استعمال سنتين. البيع لشراء غسالة أكبر، "
                                        + "ممكن التجربة قبل الشراء.",
                                "9500", true, ItemCondition.USED_GOOD, Governorate.ALEXANDRIA,
                                "Sporting", 1))),
                new Seller("youssef@demo.souqly.local", "Youssef Samir", "01212345673", List.of(
                        new Advert("laptops", "Dell XPS 15 i7, 32GB RAM, RTX 3050",
                                "Great for development and light gaming. 1TB SSD, 4K touch "
                                        + "screen, new battery fitted last month.",
                                "55000", true, ItemCondition.USED_GOOD, Governorate.GIZA,
                                "Sheikh Zayed", 2),
                        new Advert("mobiles", "Xiaomi Redmi Note 13 جديد متبرشم",
                                "Brand new, sealed in the box, 8GB / 256GB, local warranty. "
                                        + "جديد لم يفتح، ضمان الوكيل سنة.",
                                "11500", false, ItemCondition.NEW, Governorate.DAKAHLIA,
                                "Mansoura", 1),
                        new Advert("cars", "Toyota Corolla 2018, original paint",
                                "Manual gearbox, 140,000 km, economical and reliable. Some "
                                        + "scratches on the doors, engine and gearbox perfect.",
                                "690000", true, ItemCondition.USED_FAIR, Governorate.GIZA,
                                "6th of October", 2),
                        new Advert("appliances", "ثلاجة شارب 18 قدم نوفروست",
                                "لون سيلفر، استعمال سنة واحدة فقط وما زالت في الضمان. البيع "
                                        + "بسبب السفر.",
                                "21000", true, ItemCondition.USED_LIKE_NEW, Governorate.DAKAHLIA,
                                "Mansoura", 1))));

        private DemoCatalogue() {
        }
    }
}
