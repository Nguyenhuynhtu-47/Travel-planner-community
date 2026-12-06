package Travel_Planner.Travel_Planner.model.enums;

import java.util.Arrays;
import java.util.Optional;

/** Stable icon identifiers stored for itinerary categories. Keep values in sync with Flutter registries. */
public enum ItineraryCategoryIconCode {
    CATEGORY("category"),
    RESTAURANT("restaurant"),
    COFFEE("coffee"),
    COMPASS("compass"),
    MOUNTAIN("mountain"),
    BEACH("beach"),
    MUSEUM("museum"),
    LANDMARK("landmark"),
    HOTEL("hotel"),
    SPA("spa"),
    SHOPPING_BAG("shopping_bag"),
    FESTIVAL("festival"),
    HIKING("hiking"),
    SPORTS("sports"),
    CAR("car"),
    CAMERA("camera"),
    MAP("map"),
    FLIGHT("flight"),
    CAMPING("camping"),
    TEMPLE("temple"),
    TICKET("ticket"),
    MUSIC("music"),
    BOAT("boat"),
    BICYCLE("bicycle");

    private final String code;

    ItineraryCategoryIconCode(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }

    public static Optional<ItineraryCategoryIconCode> fromCode(String code) {
        if (code == null) return Optional.empty();
        return Arrays.stream(values()).filter(value -> value.code.equals(code)).findFirst();
    }

    public static boolean supports(String code) {
        return fromCode(code).isPresent();
    }
}
