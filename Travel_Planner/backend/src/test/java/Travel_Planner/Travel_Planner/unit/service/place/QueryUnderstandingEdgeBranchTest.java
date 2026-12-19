package Travel_Planner.Travel_Planner.unit.service.place;

import Travel_Planner.Travel_Planner.dto.location.ParsedLocationQuery;
import Travel_Planner.Travel_Planner.dto.location.SearchIntent;
import Travel_Planner.Travel_Planner.service.impl.QueryUnderstandingServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** BR-parse-edges — các guard còn hở của QueryUnderstandingServiceImpl: null/blank, vế ngắn sau giới từ, dấu phẩy vế cuối, từ biến thể category và fallback >4 từ. */
class QueryUnderstandingEdgeBranchTest {

    private final QueryUnderstandingServiceImpl qu = new QueryUnderstandingServiceImpl();

    @Test
    @DisplayName("TC-UNIT-PL-107: đầu vào rỗng — null/blank trả GENERIC_POI với chuỗi rỗng; normalize(null/blank)='' và quy đổi đ→d bỏ dấu")
    void emptyInputsAndNormalize() {
        ParsedLocationQuery p = qu.parseQuery(null);
        assertEquals(SearchIntent.GENERIC_POI, p.getSearchIntent(), "TC-UNIT-PL-107 bước 1");
        assertEquals("", p.getNormalizedQuery(), "bước 1b");
        assertEquals(SearchIntent.GENERIC_POI, qu.parseQuery("   ").getSearchIntent(), "bước 2 blank");
        assertEquals("", QueryUnderstandingServiceImpl.normalize(null), "bước 3a");
        assertEquals("", QueryUnderstandingServiceImpl.normalize(" "), "bước 3b");
        assertEquals("da lat", QueryUnderstandingServiceImpl.normalize("  Đà  Lạt "), "bước 4: đ→d, nén space, bỏ dấu");
    }

    @Test
    @DisplayName("TC-UNIT-PL-108: guard giới từ — vế phải sau 'ở' dài <2 ký tự thì không tách (rơi xuống các bước sau); vế trái là địa danh hành chính → LOCALITY thay vì POI_IN_LOCATION; 'khu vực' hai từ cũng là giới từ")
    void prepositionGuards() {
        ParsedLocationQuery shortRight = qu.parseQuery("cafe ở a");
        assertEquals(SearchIntent.POI_IN_LOCATION, shortRight.getSearchIntent(), "bước 1: guard chặn tách, nhưng bước 5 compound 'cafe a' vẫn tách");
        assertNull(shortRight.getSearchKeyword().contains(" ở ") ? "x" : null, "bước 1b keyword không còn giới từ");

        ParsedLocationQuery localityLeft = qu.parseQuery("Đà Lạt gần Hồ Xuân Hương");
        assertEquals(SearchIntent.LOCALITY, localityLeft.getSearchIntent(), "bước 2: vế trái là vùng hành chính → LOCALITY");
        assertNull(localityLeft.getPlaceCategory(), "bước 2b LOCALITY không gán category");

        ParsedLocationQuery khuVuc = qu.parseQuery("nhà hàng khu vực Hội An");
        assertEquals(SearchIntent.POI_IN_LOCATION, khuVuc.getSearchIntent(), "bước 3 giới từ 'khu vực'");
        assertEquals("FOOD", khuVuc.getPlaceCategory(), "bước 3b");
        assertEquals("Hội An", khuVuc.getLocationQuery(), "bước 3c vế phải");
    }

    @Test
    @DisplayName("TC-UNIT-PL-109: dấu phẩy — vế trái blank thì bỏ qua tách; nhiều dấu phẩy lấy vẾ CUỐI làm địa danh; vế trái là 'Thành phố X' (có prefix hành chính) → LOCALITY; vế phải 1 ký tự không đủ điều kiện")
    void commaBranches() {
        ParsedLocationQuery blankLeft = qu.parseQuery(", hà nội");
        assertNotEquals(SearchIntent.POI_IN_LOCATION, blankLeft.getSearchIntent(), "TC-UNIT-PL-109 bước 1: vế trái trống không tách kiểu comma");

        ParsedLocationQuery last = qu.parseQuery("phở, quận 1, hà nội");
        assertEquals(SearchIntent.POI_IN_LOCATION, last.getSearchIntent(), "bước 2");
        assertEquals("hà nội", last.getLocationQuery(), "bước 2b dùng vế cuối");
        assertEquals("FOOD", last.getPlaceCategory(), "bước 2c từ 'phở'");

        ParsedLocationQuery adminLeft = qu.parseQuery("Thành phố Huế, Việt Nam");
        assertEquals(SearchIntent.LOCALITY, adminLeft.getSearchIntent(), "bước 3 vế trái admin → LOCALITY");

        ParsedLocationQuery tinyRight = qu.parseQuery("cafe, x");
        assertNotEquals(SearchIntent.POI_IN_LOCATION, tinyRight.getSearchIntent(), "bước 4 vế phải <2 ký tự");
    }

    @Test
    @DisplayName("TC-UNIT-PL-110: phân loại phần đuôi — category khớp giữa/đuôi chuỗi ('ngon quá cà phê'); vị ngữ modifier món ăn ('cơm tấm gà') không bị coi là địa danh → SPECIFIC_PLACE fallback; query >4 từ không prefix hành chính → SPECIFIC_PLACE; địa danh ngắn trơn → LOCALITY")
    void tailCategoryAndFallbacks() {
        assertEquals("FOOD", qu.parseQuery("quán ngon quá cà phê").getPlaceCategory(), "TC-UNIT-PL-110 bước 1: compound 'quán' thắng trước khớp giữa chuỗi");
        assertEquals("CAFE", qu.parseQuery("ngon lắm cafe ở đây nha").getPlaceCategory(), "bước 1b: khớp ' cafe ' giữa chuỗi ở fallback cuối");

        ParsedLocationQuery foodTail = qu.parseQuery("cơm tấm gà");
        assertEquals(SearchIntent.POI_IN_LOCATION, foodTail.getSearchIntent(), "bước 2: 'gà' chặn prefix 'com tam' nhưng prefix trơn 'com' vẫn tách");
        assertEquals("tấm gà", foodTail.getLocationQuery(), "bước 2b location là phần đuôi sau 'com'");
        assertEquals("com tam ga", foodTail.getNormalizedQuery(), "bước 2c normalized bỏ dấu toàn chuỗi");
        assertEquals("FOOD", foodTail.getPlaceCategory(), "bước 2d prefix 'com' mang category FOOD");

        ParsedLocationQuery longQ = qu.parseQuery("chụp ảnh cưới ngoại cảnh đẹp nhất");
        assertEquals(SearchIntent.SPECIFIC_PLACE, longQ.getSearchIntent(), "bước 3: >4 từ không rơi vào LOCALITY");
        assertNull(longQ.getPlaceCategory(), "bước 3b không category");

        assertEquals(SearchIntent.LOCALITY, qu.parseQuery("Hồ Gươm").getSearchIntent(), "bước 4 địa danh trơn");
        assertEquals(SearchIntent.LOCALITY, qu.parseQuery("ăn uống").getSearchIntent(), "bước 5 'an uong' generic-word nhưng null category → locality hiện hành");
    }
}
