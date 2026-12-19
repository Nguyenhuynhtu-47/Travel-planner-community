package Travel_Planner.Travel_Planner.unit.security.auth;

import Travel_Planner.Travel_Planner.security.JwtTokenProvider;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import static org.junit.jupiter.api.Assertions.*;

/** JwtTokenProvider — fail-fast khi secret yếu/mặc định ở prod; claim tokenVersion chỉ nhận số nguyên dương vừa kiểu int. */
class JwtTokenProviderTest {

    private static JwtTokenProvider devProvider() {
        return new JwtTokenProvider(JwtTokenProvider.DEFAULT_DEV_SECRET, 86400000L, new MockEnvironment());
    }

    private static String signedToken(Object versionClaim) {
        javax.crypto.SecretKey key = Keys.hmacShaKeyFor(
                JwtTokenProvider.DEFAULT_DEV_SECRET.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var builder = Jwts.builder()
                .subject("testuser")
                .issuedAt(new java.util.Date())
                .expiration(new java.util.Date(System.currentTimeMillis() + 86400000));
        if (versionClaim != null) {
            builder.claim("tokenVersion", versionClaim);
        }
        return builder.signWith(key).compact();
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-53: Khởi tạo secret — dev dùng default OK; prod chặn default và blank; prod secret mạnh OK; mọi profile chặn secret ngắn dưới 256-bit")
    void whenSecretConfiguredInitializationEnforcesProfileRules() {
        // Bước 1 (TC cũ 34): profile dev (mặc định) + DEFAULT_DEV_SECRET -> khởi tạo bình thường
        MockEnvironment env = new MockEnvironment();
        assertDoesNotThrow(() -> new JwtTokenProvider(JwtTokenProvider.DEFAULT_DEV_SECRET, 86400000L, env),
                "TC-UNIT-AUTH-53 bước 1");

        // Bước 2 (TC cũ 35): prod + default secret -> fail-fast FATAL SECURITY CONFIGURATION ERROR
        MockEnvironment prod = new MockEnvironment();
        prod.setActiveProfiles("prod");
        IllegalStateException defaultSecret = assertThrows(IllegalStateException.class,
                () -> new JwtTokenProvider(JwtTokenProvider.DEFAULT_DEV_SECRET, 86400000L, prod),
                "TC-UNIT-AUTH-53 bước 2");
        assertTrue(defaultSecret.getMessage().contains("FATAL SECURITY CONFIGURATION ERROR"));
        assertTrue(defaultSecret.getMessage().contains("production"));

        // Bước 3 (TC cũ 36): profile alias "production" + secret blank -> vẫn fail-fast
        MockEnvironment productionAlias = new MockEnvironment();
        productionAlias.setActiveProfiles("production");
        IllegalStateException blank = assertThrows(IllegalStateException.class,
                () -> new JwtTokenProvider("   ", 86400000L, productionAlias),
                "TC-UNIT-AUTH-53 bước 3");
        assertTrue(blank.getMessage().contains("FATAL SECURITY CONFIGURATION ERROR"));

        // Bước 4 (TC cũ 37): prod + secret mạnh tự cấu hình -> OK
        MockEnvironment prodStrong = new MockEnvironment();
        prodStrong.setActiveProfiles("prod");
        String strongSecret = "A_Very_Strong_And_Secure_Random_Production_Key_1234567890!@#";
        assertDoesNotThrow(() -> new JwtTokenProvider(strongSecret, 86400000L, prodStrong),
                "TC-UNIT-AUTH-53 bước 4");

        // Bước 5 (TC cũ 38): secret ngắn hơn 32 byte -> chặn ở mọi profile với thông điệp 256-bit
        MockEnvironment envShort = new MockEnvironment();
        IllegalStateException shortSecret = assertThrows(IllegalStateException.class,
                () -> new JwtTokenProvider("too-short-key", 86400000L, envShort),
                "TC-UNIT-AUTH-53 bước 5");
        assertTrue(shortSecret.getMessage().contains("at least 256 bits (32 bytes)"));
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-54: Claim tokenVersion hợp lệ — số nguyên dương (kể cả Integer.MAX_VALUE) validate true và đọc đúng giá trị; thiếu claim là legacy token vẫn hợp lệ, version null")
    void acceptsValidTokenVersionClaims() {
        JwtTokenProvider provider = devProvider();

        // Bước 1 (TC cũ 39): tokenVersion=2 -> validate true, đọc ra 2
        String token = signedToken(2);
        assertTrue(provider.validateToken(token), "TC-UNIT-AUTH-54 bước 1");
        assertEquals(2, provider.getTokenVersionFromToken(token));

        // Bước 2 (TC cũ 40): không có claim -> legacy token validate true, version null
        String legacyToken = signedToken(null);
        assertTrue(provider.validateToken(legacyToken), "TC-UNIT-AUTH-54 bước 2");
        assertNull(provider.getTokenVersionFromToken(legacyToken));

        // Bước 3 (TC cũ 45): Integer.MAX_VALUE -> vẫn trong miền hợp lệ
        String maxIntToken = signedToken(Integer.MAX_VALUE);
        assertTrue(provider.validateToken(maxIntToken), "TC-UNIT-AUTH-54 bước 3");
        assertEquals(Integer.MAX_VALUE, provider.getTokenVersionFromToken(maxIntToken));
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-55: Claim tokenVersion bất hợp lệ — chuỗi, số âm/0, số thập phân, chuỗi số, tràn int: validate false và đọc version ném JwtException")
    void rejectsMalformedTokenVersionClaims() {
        JwtTokenProvider provider = devProvider();

        // Bước 1 (TC cũ 41): "not_a_number" -> chặn tuyệt đối, không khoan dung parse
        String malformedToken = signedToken("not_a_number");
        assertFalse(provider.validateToken(malformedToken), "TC-UNIT-AUTH-55 bước 1");
        assertThrows(JwtException.class, () -> provider.getTokenVersionFromToken(malformedToken));

        // Bước 2 (TC cũ 42): -1 và 0 không phải version hợp lệ
        String negativeToken = signedToken(-1);
        assertFalse(provider.validateToken(negativeToken), "TC-UNIT-AUTH-55 bước 2");
        assertThrows(JwtException.class, () -> provider.getTokenVersionFromToken(negativeToken));
        String zeroToken = signedToken(0);
        assertFalse(provider.validateToken(zeroToken));
        assertThrows(JwtException.class, () -> provider.getTokenVersionFromToken(zeroToken));

        // Bước 3 (TC cũ 43): 1.5 (không nguyên kiểu int) -> chặn
        String fractionalToken = signedToken(1.5);
        assertFalse(provider.validateToken(fractionalToken), "TC-UNIT-AUTH-55 bước 3");
        assertThrows(JwtException.class, () -> provider.getTokenVersionFromToken(fractionalToken));

        // Bước 4 (TC cũ 44): chuỗi số "1" cũng bị từ chối — chỉ nhận kiểu số nguyên
        String numericStringToken = signedToken("1");
        assertFalse(provider.validateToken(numericStringToken), "TC-UNIT-AUTH-55 bước 4");
        assertThrows(JwtException.class, () -> provider.getTokenVersionFromToken(numericStringToken));

        // Bước 5 (TC cũ 46): MAX_VALUE+1 và Long.MAX_VALUE -> ngoài miền int, chặn
        String maxPlusOneToken = signedToken((long) Integer.MAX_VALUE + 1L);
        assertFalse(provider.validateToken(maxPlusOneToken), "TC-UNIT-AUTH-55 bước 5");
        assertThrows(JwtException.class, () -> provider.getTokenVersionFromToken(maxPlusOneToken));
        String veryLargeToken = signedToken(Long.MAX_VALUE);
        assertFalse(provider.validateToken(veryLargeToken));
        assertThrows(JwtException.class, () -> provider.getTokenVersionFromToken(veryLargeToken));
    }
}
