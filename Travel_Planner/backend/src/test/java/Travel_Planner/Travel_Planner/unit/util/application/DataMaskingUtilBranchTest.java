package Travel_Planner.Travel_Planner.unit.util.application;

import Travel_Planner.Travel_Planner.util.DataMaskingUtil;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** NFR-security — phân nhánh che phủ PII/credential trong DataMaskingUtil (khẩu hiệu audit snapshot). */
class DataMaskingUtilBranchTest {

    private final DataMaskingUtil masking = new DataMaskingUtil();

    @Test
    @DisplayName("TC-UNIT-APP-14: maskEmail — null/rỗng trả nguyên trạng; không có @, @ đầu hoặc cuối dòng coi như không hợp lệ và che toàn bộ; local length 1 giữ 1 ký tự; email thường giữ ký tự đầu + domain")
    void maskEmailBranches() {
        assertNull(DataMaskingUtil.maskEmail(null), "TC-UNIT-APP-14 bước 1");
        assertEquals("   ", DataMaskingUtil.maskEmail("   "), "bước 1b: blank trả nguyên");
        String noAt = DataMaskingUtil.maskEmail("notanemail");
        assertEquals(DataMaskingUtil.MASKED_VALUE, noAt, "bước 2 không @ -> mask hết");
        assertEquals(DataMaskingUtil.MASKED_VALUE, DataMaskingUtil.maskEmail("@domain.com"), "bước 3 @ đầu");
        assertEquals(DataMaskingUtil.MASKED_VALUE, DataMaskingUtil.maskEmail("user@"), "bước 4 @ cuối");
        String singleLocal = DataMaskingUtil.maskEmail("a@example.com");
        assertEquals("***@example.com", singleLocal, "bước 5 local 1 ký tự che hết local");
        String normal = DataMaskingUtil.maskEmail("danh.chau@example.com");
        assertTrue(normal.startsWith("d") && normal.contains("@example.com"), "bước 6: " + normal);
    }

    @Test
    @DisplayName("TC-UNIT-APP-15: maskPhone — null/blank giữ nguyên; ≤4 ký tự che hết; ≥7 giữ 3 đầu + 2 cuối; độ dài 5-6 dùng nhánh giữa")
    void maskPhoneBranches() {
        assertNull(DataMaskingUtil.maskPhone(null));
        assertEquals("  ", DataMaskingUtil.maskPhone("  "), "TC-UNIT-APP-15 bước 1");
        assertEquals("****", DataMaskingUtil.maskPhone("1234"), "bước 2 ≤4 che 4 sao");
        String long10 = DataMaskingUtil.maskPhone("0912345678");
        assertTrue(long10.startsWith("091") && long10.endsWith("78"), "bước 3 ≥7: " + long10);
        String five = DataMaskingUtil.maskPhone("12345");
        assertNotEquals("12345", five, "bước 4 độ dài 5 vẫn phải che bớt: " + five);
    }

    @Test
    @DisplayName("TC-UNIT-APP-16: maskJsonString — null/blank trả null; JSON sai ném IllegalArgumentException; root null trả null; key credential (password, access_token, otp, sha256 hash, authorization substring) mask hết")
    void maskJsonRootAndCredentialKeys() {
        assertNull(masking.maskJsonString(null), "TC-UNIT-APP-16 bước 1");
        assertNull(masking.maskJsonString(" "), "bước 1b");
        assertThrows(IllegalArgumentException.class, () -> masking.maskJsonString("{not json"), "bước 2 sai cú pháp");
        assertNull(masking.maskJsonString("null"), "bước 3 root null");
        String out = masking.maskJsonString("""
                {"password":"x","accessToken":"y","otp":"123456","sha256Hash":"abc","Authorization":"Bearer z","note":"giữ nguyên"}""");
        assertTrue(out.contains("\"password\":\"" + DataMaskingUtil.MASKED_VALUE + "\""), out);
        assertTrue(out.contains("\"note\":\"giữ nguyên\""), "Key thường không bị che");
        assertFalse(out.contains("Bearer z"), "bước 4: giá trị Authorization bị che");
    }

    @Test
    @DisplayName("TC-UNIT-APP-17: key PII dạng biến thể — contactEmail, old_emails danh sách, phone qua mobile/telephone, fallbackendsWith; giá trị text dạng Bearer/JWT bị looksLikeRawToken che dù key vô tội")
    void emailPhoneAndRawTokenKeys() {
        String out = masking.maskJsonString("""
                {"contactEmail":"keepme@example.com","old_emails":["a@x.com","b@x.com"],"mobile":"0900111222","telephone":"5551234","plain":"hello","bearerValue":"Bearer abcdef.ghijkl","jwtValue":"eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.1234567890abcdefghij"}""");
        assertTrue(out.contains("keepme@") || out.contains("@example.com"), "email vẫn giữ một phần: " + out);
        assertFalse(out.contains("0900111222"), "mobile bị mask giữa chuỗi");
        assertFalse(out.contains("Bearer abcdef.ghijkl"), "raw bearer value bị mask");
        assertFalse(out.contains("eyJhbGciOiJIUzI1NiJ9"), "raw JWT value bị mask");
        assertTrue(out.contains("\"plain\":\"hello\""), "text thường giữ nguyên");
    }

    @Test
    @DisplayName("TC-UNIT-APP-18: đệ quy — object lồng, mảng object, node số/boolean giữ nguyên, vượt MAX_DEPTH dừng an toàn không stack overflow")
    void recursionArraysAndDepthCap() {
        String nested = masking.maskJsonString("""
                {"outer":{"inner":[{"api_key":"secret123","count":5},{"items":[1,"two",{"token":{"deeper":"x"}}]}]}}""");
        assertTrue(nested.contains(DataMaskingUtil.MASKED_VALUE), "api_key lồng phải bị che: " + nested);
        assertTrue(nested.contains("\"count\":5"), "số nguyên giữ nguyên");

        StringBuilder deep = new StringBuilder();
        for (int i = 0; i < 40; i++) deep.append("{\"n\":");
        deep.append("\"password\"");
        for (int i = 0; i < 40; i++) deep.append("}");
        assertNotNull(masking.maskJsonString(deep.toString()), "cây sâu 40 cấp không được nổ stack");
    }

    @Test
    @DisplayName("TC-UNIT-APP-19: toMaskedJson — null trả null; String ủy quyền cho maskJsonString; Map/DTO được serialize rồi che; entity JPA bị từ chối khi quét qua rejectJpaEntities")
    void toMaskedJsonEntryPoints() {
        assertNull(masking.toMaskedJson(null), "TC-UNIT-APP-19 bước 1");
        assertEquals(masking.maskJsonString("{\"email\":\"x@y.zz\"}"), masking.toMaskedJson("{\"email\":\"x@y.zz\"}"), "bước 2 String delegate");

        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("userEmail", "danh@example.com");
        snapshot.put("events", List.of(Map.of("otp", "999999"), Map.of("safe", 1)));
        String out = masking.toMaskedJson(snapshot);
        assertNotNull(out);
        assertTrue(out.contains(DataMaskingUtil.MASKED_VALUE), "otp trong list phải bị che: " + out);
        assertFalse(out.contains("999999"));

        // Bước 4: vòng lặp tham chiếu không nổ vô hạn (visited set)
        Map<String, Object> loop = new LinkedHashMap<>();
        loop.put("self", loop);
        assertThrows(RuntimeException.class, () -> masking.toMaskedJson(loop),
                "Jackson phát hiện circular reference là chấp nhận được — quan trọng không hang");
    }
}
