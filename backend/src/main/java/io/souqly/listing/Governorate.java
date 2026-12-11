package io.souqly.listing;

/**
 * Egypt's governorates, as an enum rather than free text.
 *
 * <p>A free-text location field fills up with "Alex", "alexandria", "اسكندرية" and "Alexandira",
 * and then no filter can ever match reliably. Fixing the list at the type level costs a migration
 * when a governorate is added and buys a filter that always works.
 */
public enum Governorate {
    CAIRO("Cairo", "القاهرة"),
    GIZA("Giza", "الجيزة"),
    ALEXANDRIA("Alexandria", "الإسكندرية"),
    DAKAHLIA("Dakahlia", "الدقهلية"),
    RED_SEA("Red Sea", "البحر الأحمر"),
    BEHEIRA("Beheira", "البحيرة"),
    FAYOUM("Fayoum", "الفيوم"),
    GHARBIA("Gharbia", "الغربية"),
    ISMAILIA("Ismailia", "الإسماعيلية"),
    MENOFIA("Menofia", "المنوفية"),
    MINYA("Minya", "المنيا"),
    QALYUBIA("Qalyubia", "القليوبية"),
    NEW_VALLEY("New Valley", "الوادي الجديد"),
    SUEZ("Suez", "السويس"),
    ASWAN("Aswan", "أسوان"),
    ASSIUT("Assiut", "أسيوط"),
    BENI_SUEF("Beni Suef", "بني سويف"),
    PORT_SAID("Port Said", "بورسعيد"),
    DAMIETTA("Damietta", "دمياط"),
    SHARQIA("Sharqia", "الشرقية"),
    SOUTH_SINAI("South Sinai", "جنوب سيناء"),
    KAFR_EL_SHEIKH("Kafr El Sheikh", "كفر الشيخ"),
    MATROUH("Matrouh", "مطروح"),
    LUXOR("Luxor", "الأقصر"),
    QENA("Qena", "قنا"),
    NORTH_SINAI("North Sinai", "شمال سيناء"),
    SOHAG("Sohag", "سوهاج");

    private final String nameEn;
    private final String nameAr;

    Governorate(String nameEn, String nameAr) {
        this.nameEn = nameEn;
        this.nameAr = nameAr;
    }

    public String nameEn() {
        return nameEn;
    }

    public String nameAr() {
        return nameAr;
    }
}
