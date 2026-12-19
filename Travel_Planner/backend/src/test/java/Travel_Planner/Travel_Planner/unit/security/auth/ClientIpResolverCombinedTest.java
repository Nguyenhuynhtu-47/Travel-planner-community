package Travel_Planner.Travel_Planner.unit.security.auth;

import Travel_Planner.Travel_Planner.security.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ClientIpResolverTest {

    private ClientIpResolver resolver;

    @BeforeEach
    void setUp() {
        // Configure trusted proxies: loopback and internal proxies 10.0.0.1 and 10.0.0.2
        resolver = new ClientIpResolver("127.0.0.1, 0:0:0:0:0:0:0:1, ::1, 10.0.0.1, 10.0.0.2");
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-47: Client không đáng tin nối trực tiếp — gửi kèm X-Forwarded-For/X-Real-IP giả mạo vẫn bị bỏ qua, trả đúng IP socket")
    void untrustedDirectSocketIgnoresSpoofedHeaders() {
        // Bước 1 (TC cũ 18): client 203.0.113.50 spoof cả hai header -> giữ nguyên socket IP
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("203.0.113.50"); // Direct untrusted client socket IP
        request.addHeader("X-Forwarded-For", "198.51.100.99"); // Spoofed header
        request.addHeader("X-Real-IP", "198.51.100.99");
        assertEquals("203.0.113.50", resolver.resolveClientIp(request), "TC-UNIT-AUTH-47 bước 1");

        // Bước 2 (TC cũ 30 - gộp vì trùng hành vi với bước 1, chỉ khác IP): 198.51.100.5 spoof XFF -> vẫn trả socket IP
        MockHttpServletRequest spoof = new MockHttpServletRequest();
        spoof.setRemoteAddr("198.51.100.5"); // Untrusted direct connection
        spoof.addHeader("X-Forwarded-For", "1.2.3.4"); // Spoofed header attempt
        assertEquals("198.51.100.5", resolver.resolveClientIp(spoof),
                "Must ignore X-Forwarded-For when remote address is not a trusted proxy");
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-48: Chuỗi proxy đáng tin — duyệt X-Forwarded-For phải→trái bỏ qua mọi hop đã tin và IPv6 loopback để lấy IP client thật, chặn Spoof bên trái")
    void trustedChainRightToLeftTraversal() {
        // Bước 1 (TC cũ 19): attacker spoof "1.1.1.1", proxy đáng tin appended IP thật bên phải -> chọn 203.0.113.195
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1"); // Trusted proxy socket
        request.addHeader("X-Forwarded-For", "1.1.1.1, 203.0.113.195");
        assertEquals("203.0.113.195", resolver.resolveClientIp(request), "TC-UNIT-AUTH-48 bước 1");

        // Bước 2 (TC cũ 20): nhiều proxy liên tiếp (8.8.8.8 spoof, 203.0.113.195, 10.0.0.2) -> bỏ qua hết hop tin cậy
        MockHttpServletRequest multi = new MockHttpServletRequest();
        multi.setRemoteAddr("10.0.0.1"); // Trusted edge proxy
        multi.addHeader("X-Forwarded-For", "8.8.8.8, 203.0.113.195, 10.0.0.2");
        assertEquals("203.0.113.195", resolver.resolveClientIp(multi), "TC-UNIT-AUTH-48 bước 2");

        // Bước 3 (TC cũ 29): socket là loopback 127.0.0.1 — header "203.0.113.195, 10.0.0.1" cũng phải bỏ hop tin cậy cuối
        MockHttpServletRequest loopback = new MockHttpServletRequest();
        loopback.setRemoteAddr("127.0.0.1"); // Trusted proxy
        loopback.addHeader("X-Forwarded-For", "203.0.113.195, 10.0.0.1");
        assertEquals("203.0.113.195", resolver.resolveClientIp(loopback), "TC-UNIT-AUTH-48 bước 3");

        // Bước 4 (TC cũ 31): biến thể IPv6 loopback "0:0:0:0:0:0:0:1" cũng được tin khi duyệt chuỗi
        MockHttpServletRequest v6Loop = new MockHttpServletRequest();
        v6Loop.setRemoteAddr("0:0:0:0:0:0:0:1");
        v6Loop.addHeader("X-Forwarded-For", "198.51.100.77");
        assertEquals("198.51.100.77", resolver.resolveClientIp(v6Loop), "TC-UNIT-AUTH-48 bước 4");
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-49: Hop trung gian không đáng tin trong chuỗi — dừng tại hop đầu tiên từ phải không nằm trong danh sách, không tin gì bên trái nó")
    void resolveClientIp_whenUntrustedProxyInChain_shouldStopAtUntrustedIntermediary() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1"); // Trusted proxy
        request.addHeader("X-Forwarded-For", "1.1.1.1, 198.51.100.4");
        // 198.51.100.4 không trong trustedProxies -> không thể tin 1.1.1.1 bên trái
        assertEquals("198.51.100.4", resolver.resolveClientIp(request), "TC-UNIT-AUTH-49");
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-50: Làm sạch định dạng IP — bỏ dấu ngoặc kép, cắt ngoặc vuông + port IPv6, gỡ port IPv4 cả ở remoteAddr lẫn header")
    void ipHygieneStripsQuotesPortsAndBrackets() {
        // Bước 1 (TC cũ 24): remoteAddr "[2001:db8:cafe::17]:8080" -> 2001:db8:cafe::17
        MockHttpServletRequest v6 = new MockHttpServletRequest();
        v6.setRemoteAddr("[2001:db8:cafe::17]:8080");
        assertEquals("2001:db8:cafe::17", resolver.resolveClientIp(v6), "TC-UNIT-AUTH-50 bước 1");

        // Bước 2 (TC cũ 25): remoteAddr "198.51.100.14:54321" -> 198.51.100.14
        MockHttpServletRequest v4 = new MockHttpServletRequest();
        v4.setRemoteAddr("198.51.100.14:54321");
        assertEquals("198.51.100.14", resolver.resolveClientIp(v4), "TC-UNIT-AUTH-50 bước 2");

        // Bước 3 (TC cũ 32, gộp TC cũ 26): header qua proxy tin cậy — port, IPv6 trong ngoặc kép+vuông, quote trần đều được làm sạch
        MockHttpServletRequest req1 = new MockHttpServletRequest();
        req1.setRemoteAddr("127.0.0.1");
        req1.addHeader("X-Forwarded-For", "198.51.100.1:8080");
        assertEquals("198.51.100.1", resolver.resolveClientIp(req1), "TC-UNIT-AUTH-50 bước 3a");

        MockHttpServletRequest req2 = new MockHttpServletRequest();
        req2.setRemoteAddr("127.0.0.1");
        req2.addHeader("X-Forwarded-For", "\"[2001:db8::1]:8080\"");
        assertEquals("2001:db8::1", resolver.resolveClientIp(req2), "TC-UNIT-AUTH-50 bước 3b");

        MockHttpServletRequest req3 = new MockHttpServletRequest();
        req3.setRemoteAddr("127.0.0.1");
        req3.addHeader("X-Forwarded-For", "\"203.0.113.50\"");
        assertEquals("203.0.113.50", resolver.resolveClientIp(req3), "TC-UNIT-AUTH-50 bước 3c");
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-51: Phần tử rác trong X-Forwarded-For — IP bất hợp pháp, rỗng, chuỗi 'unknown' bị bỏ qua tới ứng viên hợp lệ đầu tiên")
    void malformedAndUnknownParts_skipsToFirstValid() {
        // Bước 1 (TC cũ 22): "spoofed-ip, 999.999.999.999, , 203.0.113.88" -> bỏ 3 phần tử đầu
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", "spoofed-ip, 999.999.999.999, , 203.0.113.88");
        assertEquals("203.0.113.88", resolver.resolveClientIp(request), "TC-UNIT-AUTH-51 bước 1");

        // Bước 2 (TC cũ 33): ",   , unknown, 203.0.113.88, 10.0.0.1" -> bỏ trống/unknown, bỏ hop tin cậy
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("127.0.0.1");
        req.addHeader("X-Forwarded-For", ",   , unknown, 203.0.113.88, 10.0.0.1");
        assertEquals("203.0.113.88", resolver.resolveClientIp(req), "TC-UNIT-AUTH-51 bước 2");
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-52: X-Real-IP từ proxy tin cậy + các ca thiếu input — trả IP thật; request null hoặc remoteAddr rỗng -> 'unknown' an toàn")
    void trustedRealIpAndFallbacks() {
        // Bước 1 (TC cũ 23): proxy tin cậy chỉ gửi X-Real-IP (không có XFF) -> dùng giá trị đó
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Real-IP", "203.0.113.196");
        assertEquals("203.0.113.196", resolver.resolveClientIp(request), "TC-UNIT-AUTH-52 bước 1");

        // Bước 2 (TC cũ 27): request null -> unknown
        assertEquals("unknown", resolver.resolveClientIp(null), "TC-UNIT-AUTH-52 bước 2");

        // Bước 3 (TC cũ 28): remoteAddr rỗng -> unknown
        MockHttpServletRequest empty = new MockHttpServletRequest();
        empty.setRemoteAddr("");
        assertEquals("unknown", resolver.resolveClientIp(empty), "TC-UNIT-AUTH-52 bước 3");
    }
}

class ClientIpResolverBehaviorTest {

    private final ClientIpResolver resolver = new ClientIpResolver("127.0.0.1,0:0:0:0:0:0:0:1,::1");

    private HttpServletRequest req(String remote, String xff, String realIp) {
        HttpServletRequest r = mock(HttpServletRequest.class);
        when(r.getRemoteAddr()).thenReturn(remote);
        when(r.getHeader("X-Forwarded-For")).thenReturn(xff);
        when(r.getHeader("X-Real-IP")).thenReturn(realIp);
        return r;
    }

    private HttpServletRequest req(String remote) {
        HttpServletRequest r = mock(HttpServletRequest.class);
        when(r.getRemoteAddr()).thenReturn(remote);
        return r;
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-63: resolveClientIp — request null → unknown; remote không phải proxy → trả chính nó nếu hợp lệ, 'unknown'/rỗng/bịa → unknown")
    void nonProxyRemoteIsAuthoritative() {
        assertEquals("unknown", resolver.resolveClientIp(null), "TC-UNIT-AUTH-63 bước 1");
        assertEquals("203.0.113.7", resolver.resolveClientIp(req("203.0.113.7", "8.8.8.8", null)), "bước 2: header từ client ngoài bị bỏ qua");
        assertEquals("unknown", resolver.resolveClientIp(req("not-an-ip")), "bước 3a ip bịa");
        assertEquals("unknown", resolver.resolveClientIp(req("")), "bước 3b rỗng");
        assertEquals("unknown", resolver.resolveClientIp(req("UNKNOWN")), "bước 3c chữ unknown");
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-64: sau proxy tin cậy — quét XFF phải→trái lấy IP đầu tiên không tin cậy; phần tử sai format/proxy trung gian bị bỏ qua; mọi phần tử đều tin cậy thì rơi xuống X-Real-IP rồi remote")
    void xffRightToLeftWalk() {
        assertEquals("198.51.100.9", resolver.resolveClientIp(req("127.0.0.1", "198.51.100.9, 127.0.0.1", null)), "TC-UNIT-AUTH-64 bước 1");
        assertEquals("203.0.113.5", resolver.resolveClientIp(req("127.0.0.1", "203.0.113.5, garbage, ::1", null)), "bước 2: 'garbage' skip, ::1 là proxy tin cậy, tiếp tục trái");
        assertEquals("127.0.0.1", resolver.resolveClientIp(req("127.0.0.1", "127.0.0.1, ::1", null)), "bước 3: toàn proxy → fallback remote hợp lệ");
        assertEquals("127.0.0.1", resolver.resolveClientIp(req("127.0.0.1", "   ", null)), "bước 3b xff blank bỏ qua");
        assertEquals("127.0.0.1", resolver.resolveClientIp(req("127.0.0.1", "999.1.1.1, 1.2.3.4.5", null)), "bước 4: không phần tử hợp lệ nào");
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-65: X-Real-IP dự phòng — chỉ nhận khi hợp lệ VÀ không phải proxy; rỗng/null/invalid/trusted đều rơi về remote chuẩn hóa")
    void realIpFallbackRules() {
        assertEquals("203.0.113.44", resolver.resolveClientIp(req("127.0.0.1", null, "203.0.113.44")), "TC-UNIT-AUTH-65 bước 1");
        assertEquals("127.0.0.1", resolver.resolveClientIp(req("127.0.0.1", null, "127.0.0.1")), "bước 2: trusted real-ip không được trả");
        assertEquals("127.0.0.1", resolver.resolveClientIp(req("127.0.0.1", null, "zzz")), "bước 3: invalid real-ip");
        assertEquals("127.0.0.1", resolver.resolveClientIp(req("127.0.0.1", null, "  ")), "bước 4: blank real-ip");
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-66: isValidIp IPv4 — bốn bát phân 0-255 không số đệm; loại thiếu/thừa octet, rỗng, ký tự lạ, >255, dài >3, số âm")
    void ipv4ValidationMatrix() {
        assertTrue(resolver.isValidIp("0.0.0.0"), "TC-UNIT-AUTH-66 bước 1 biên thấp");
        assertTrue(resolver.isValidIp("255.255.255.255"), "bước 2 biên cao");
        assertFalse(resolver.isValidIp("256.1.1.1"), "bước 3a >255");
        assertFalse(resolver.isValidIp("01.2.3.4"), "bước 3b số đệm 01");
        assertFalse(resolver.isValidIp("1.2.3"), "bước 4 thiếu octet");
        assertFalse(resolver.isValidIp("1.2.3.4.5"), "bước 5 thừa octet");
        assertFalse(resolver.isValidIp("1..2.3"), "bước 6 octet rỗng");
        assertFalse(resolver.isValidIp("1.2.3.1000"), "bước 7 dài >3");
        assertFalse(resolver.isValidIp("1.2.3.a"), "bước 8 ký tự lạ");
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-67: isValidIp IPv6 — phải chứa :, 3-8 nhóm hex ≤4 ký tự; không ':' thì false; >8 nhóm chỉ hợp lệ khi có '::'; nhóm chứa ký tự không hex bị loại")
    void ipv6ValidationMatrix() {
        assertTrue(resolver.isValidIp("fe80:0:0:0:0:0:0:1"), "TC-UNIT-AUTH-67 bước 1 8 nhóm");
        assertTrue(resolver.isValidIp("::1"), "bước 2 dạng nén");
        assertTrue(resolver.isValidIp("2001:db8::FF"), "bước 3 hex hoa");
        assertFalse(resolver.isValidIp("12345::"), "bước 4 nhóm >4 ký tự");
        assertFalse(resolver.isValidIp("g001::1"), "bước 5 không hex");
        assertFalse(resolver.isValidIp("a:b"), "bước 6 quá ít nhóm không có ::");
        assertFalse(resolver.isValidIp("1:2:3:4:5:6:7:8:9"), "bước 7 >8 nhóm không '::' bị chặn ở guard độ dài");
        assertTrue(resolver.isValidIp("1:2:3:4:5:6:7:8"), "bước 7b đúng 8 nhóm");
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-68: isTrustedProxy — null/blank false; '::1' ↔ '0:0:0:0:0:0:0:1' quy tương đương hai chiều; ip thường khớp exact; cấu hình có phần tử rỗng/khoảng trắng vẫn chuẩn hóa")
    void trustedProxyEquivalence() {
        assertFalse(resolver.isTrustedProxy(null), "TC-UNIT-AUTH-68 bước 1a");
        assertFalse(resolver.isTrustedProxy(" "), "bước 1b");
        assertTrue(resolver.isTrustedProxy("::1"), "bước 2");
        assertTrue(resolver.isTrustedProxy("0:0:0:0:0:0:0:1"), "bước 3");
        assertFalse(resolver.isTrustedProxy("8.8.8.8"), "bước 4");
        var sparse = new ClientIpResolver(" 127.0.0.1 , , ::1 ");
        assertTrue(sparse.isTrustedProxy("127.0.0.1"), "bước 5 trim entry");
        var emptyList = new ClientIpResolver("");
        assertFalse(emptyList.isTrustedProxy("127.0.0.1"), "bước 6 cấu hình rỗng không tin ai");
    }

    @Test
    @DisplayName("TC-UNIT-AUTH-69: cleanIp — null → rỗng; trim; bỏ quote bọc ngoài; [v6]:port → v6; ipv4:port → ipv4 (một dấu ':'); hai dấu ':' trở lên giữ nguyên (không phải port)")
    void cleanIpForms() {
        assertEquals("", resolver.cleanIp(null), "TC-UNIT-AUTH-69 bước 1");
        assertEquals("10.0.0.1", resolver.cleanIp("  10.0.0.1  "), "bước 2 trim");
        assertEquals("198.51.100.1", resolver.cleanIp("\"198.51.100.1\""), "bước 3 quote");
        assertEquals("2001:db8::1", resolver.cleanIp("[2001:db8::1]:8080"), "bước 4 ngoặc v6");
        assertEquals("198.51.100.1", resolver.cleanIp("198.51.100.1:8080"), "bước 5 v6-like port");
        assertEquals("fe80::1", resolver.cleanIp("fe80::1"), "bước 6 v6 nhiều ':' giữ nguyên");
        assertEquals("\"x", resolver.cleanIp("\"x"), "bước 7 quote lẻ không cắt");
    }
}
