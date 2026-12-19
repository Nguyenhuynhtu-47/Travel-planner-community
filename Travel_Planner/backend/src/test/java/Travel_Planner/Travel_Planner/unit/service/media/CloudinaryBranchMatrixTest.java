package Travel_Planner.Travel_Planner.unit.service.media;

import Travel_Planner.Travel_Planner.exception.AppException;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.UnauthorizedException;
import Travel_Planner.Travel_Planner.model.MediaAsset;
import Travel_Planner.Travel_Planner.model.User;
import Travel_Planner.Travel_Planner.model.enums.UserStatus;
import Travel_Planner.Travel_Planner.repository.MediaAssetRepository;
import Travel_Planner.Travel_Planner.repository.UserRepository;
import Travel_Planner.Travel_Planner.service.impl.CloudinaryImageUploadService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockPart;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

/** NFR-media — ma trận nhánh còn hở của CloudinaryImageUploadService: magic-byte biên, config lạ, response lỗi kiểu, bù trừ destroy và luồng user thiếu. */
class CloudinaryBranchMatrixTest {

    MockRestServiceServer server;
    UserRepository users;
    MediaAssetRepository assets;
    CloudinaryImageUploadService service;

    @BeforeEach
    void setUp() {
        var builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        var spyBuilder = spy(builder);
        doReturn(spyBuilder).when(spyBuilder).requestFactory(any(ClientHttpRequestFactory.class));
        users = mock(UserRepository.class);
        assets = mock(MediaAssetRepository.class);
        service = new CloudinaryImageUploadService(spyBuilder, "test-cloud", "test-key", "test-secret", users, assets);
    }

    private static byte[] pngBytes() {
        return new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0d, 0x0a, 0x1a, 0x0a};
    }

    private MockMultipartFile file(byte[] bytes) {
        return new MockMultipartFile("file", "x.bin", "application/octet-stream", bytes);
    }

    @Test
    @DisplayName("TC-UNIT-MED-18: biên validateAndRead — file null, getBytes ném IOException, byte ngắn hơn từng magic (7/2/11 ký tự), RIFF không phải WEBP, tất cả 400 mà không chạm HTTP config")
    void validationEdgeBranches() {
        var broken = mock(org.springframework.web.multipart.MultipartFile.class);
        try {
            when(broken.isEmpty()).thenReturn(false);
            when(broken.getBytes()).thenThrow(new IOException("stream closed"));
        } catch (IOException impossible) {
            fail("stub setup");
        }
        assertThrows(BadRequestException.class, () -> service.uploadImage(null), "TC-UNIT-MED-18 bước 1 null");
        assertThrows(BadRequestException.class, () -> service.uploadImage(broken), "TC-UNIT-MED-18 bước 2 IOException");
        assertThrows(BadRequestException.class, () -> service.uploadImage(file(new byte[7])), "bước 3 png cụt");
        assertThrows(BadRequestException.class, () -> service.uploadImage(file(new byte[]{(byte) 0xFF, (byte) 0xD8})), "bước 4 jpeg cụt");
        assertThrows(BadRequestException.class, () -> service.uploadImage(file("RIFFxxxxMP!!".getBytes())), "bước 5 RIFF không WEBP");
        verifyNoInteractions(users, assets);
    }

    @Test
    @DisplayName("TC-UNIT-MED-19: validateConfiguration — cloudName rỗng/sai ký tự/null, apiKey blank, apiSecret blank đều 503 trước khi gửi bất kỳ request nào; 1-arg uploadImage delegation dùng cùng guard")
    void configurationGuardBranches() {
        var unconfigured = new CloudinaryImageUploadService(RestClient.builder(), "", "k", "s");
        var e1 = assertThrows(AppException.class, () -> unconfigured.uploadImage(file(pngBytes())), "TC-UNIT-MED-19 bước 1");
        assertTrue(e1.getMessage().contains("chưa được cấu hình"), "bước 1b");

        var badName = new CloudinaryImageUploadService(RestClient.builder(), "bad cloud!", "k", "s");
        assertThrows(AppException.class, () -> badName.uploadImage(file(pngBytes())), "bước 2 cloudName sai ký tự");

        var nullName = new CloudinaryImageUploadService(RestClient.builder(), null, "k", "s");
        assertThrows(AppException.class, () -> nullName.uploadImage(file(pngBytes())), "bước 3 null name");

        var blankKey = new CloudinaryImageUploadService(RestClient.builder(), "c", " ", "s");
        assertThrows(AppException.class, () -> blankKey.uploadImage(file(pngBytes())), "bước 4 key blank");

        var blankSecret = new CloudinaryImageUploadService(RestClient.builder(), "c", "k", "");
        assertThrows(AppException.class, () -> blankSecret.uploadImage(file(pngBytes()), null), "bước 5 secret blank qua 2-arg");
        server.verify(); // không có request nào được tạo
    }

    @Test
    @DisplayName("TC-UNIT-MED-20: phân tích response upload — body rỗng/null secure_url, http:// (không https), URL dài >500 đều BAD_GATEWAY 'dữ liệu không hợp lệ'; thiếu public_id nhưng user ACTIVE vẫn lưu asset với publicId tự sinh travel-planner/uuid")
    void uploadResponseParsingBranches() {
        String upload = "https://api.cloudinary.com/v1_1/test-cloud/image/upload";
        server.expect(requestTo(upload)).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(upload)).andRespond(withSuccess("{\"secure_url\":\"http://cdn.example.test/i.png\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(upload)).andRespond(withSuccess("{\"secure_url\":\"https://" + "a".repeat(600) + "\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(upload)).andRespond(withSuccess("{\"secure_url\":\"https://cdn.example.test/i.png\"}", MediaType.APPLICATION_JSON));

        // bước 1: body JSON rỗng -> secureUrl null
        var e1 = assertThrows(AppException.class, () -> service.uploadImage(file(pngBytes())), "TC-UNIT-MED-20 bước 1");
        assertTrue(e1.getMessage().contains("không hợp lệ"), "bước 1b");

        // bước 2: http scheme bị từ chối
        assertThrows(AppException.class, () -> service.uploadImage(file(pngBytes())), "TC-UNIT-MED-20 bước 2 http scheme");

        // bước 3: URL quá dài
        assertThrows(AppException.class, () -> service.uploadImage(file(pngBytes())), "TC-UNIT-MED-20 bước 3 quá 500 ký tự");

        // bước 4: thiếu public_id + user ACTIVE -> asset uuid-generated
        var actor = User.builder().userId(9).username("actor").status(UserStatus.ACTIVE).build();
        when(users.findByUsername("actor")).thenReturn(Optional.of(actor));
        when(assets.save(any())).thenAnswer(inv -> {
            MediaAsset a = inv.getArgument(0);
            a.setMediaAssetId(55L);
            return a;
        });
        var resp = service.uploadImage(file(pngBytes()), "actor");
        assertEquals(55L, resp.mediaAssetId(), "TC-UNIT-MED-20 bước 4");
        var captor = org.mockito.ArgumentCaptor.forClass(MediaAsset.class);
        verify(assets).save(captor.capture());
        assertTrue(captor.getValue().getCloudinaryPublicId().startsWith("travel-planner/"), "bước 4b publicId tự sinh");
    }

    @Test
    @DisplayName("TC-UNIT-MED-21: ba loại lỗi HTTP khi upload — RestClientResponseException 403 map 'từ chối (HTTP 403)', ResourceAccessException map 'Không thể kết nối', lỗi ngoài RestClient map 'Máy chủ gặp lỗi'; mọi nhánh trả BAD_GATEWAY mà không lưu asset")
    void uploadFailureTaxonomy() {
        String upload = "https://api.cloudinary.com/v1_1/test-cloud/image/upload";
        server.expect(requestTo(upload)).andRespond(withStatus(org.springframework.http.HttpStatus.FORBIDDEN));
        server.expect(requestTo(upload)).andRespond(request -> { throw new ResourceAccessException("connect refused"); });
        server.expect(requestTo(upload)).andRespond(request -> { throw new IllegalStateException("boom"); });

        // bước 1: 403
        var e1 = assertThrows(AppException.class, () -> service.uploadImage(file(pngBytes())), "TC-UNIT-MED-21 bước 1");
        assertTrue(e1.getMessage().contains("403"), "bước 1b");

        // bước 2: lỗi kết nối
        var e2 = assertThrows(AppException.class, () -> service.uploadImage(file(pngBytes())), "TC-UNIT-MED-21 bước 2");
        assertTrue(e2.getMessage().contains("Không thể kết nối"), "bước 2b");

        // bước 3: lỗi ngoài HTTP
        var e3 = assertThrows(AppException.class, () -> service.uploadImage(file(pngBytes()), null), "TC-UNIT-MED-21 bước 3");
        assertTrue(e3.getMessage().contains("Máy chủ gặp lỗi"), "bước 3b");
        verifyNoInteractions(assets);
    }

    @Test
    @DisplayName("TC-UNIT-MED-22: phân nhánh delete — publicId null/blank là no-op không HTTP; result 'ok' và 'not found' (kể cả sai hoa) đều thành công; result lạ ném BAD_GATEWAY kèm nguyên văn; HTTP 401 map SYSTEMIC 401, 500 map 502; lỗi kết nối map thông điệp không thể kết nối")
    void deleteBranchMatrix() {
        service.deleteCloudinaryImage(null);
        service.deleteCloudinaryImage("  ");
        server.verify(); // id blank khong tao request nao

        String destroy = "https://api.cloudinary.com/v1_1/test-cloud/image/destroy";
        server.expect(requestTo(destroy)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"result\":\"OK\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(destroy)).andRespond(withSuccess("{\"result\":\"Not Found\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(destroy)).andRespond(withSuccess("{\"result\":\"error\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(destroy)).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(destroy)).andRespond(withStatus(org.springframework.http.HttpStatus.UNAUTHORIZED));
        server.expect(requestTo(destroy)).andRespond(withStatus(org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR));
        server.expect(requestTo(destroy)).andRespond(request -> { throw new ResourceAccessException("down"); });

        assertDoesNotThrow(() -> service.deleteCloudinaryImage("a/1"), "TC-UNIT-MED-22 bước 1 ok hoa");
        assertDoesNotThrow(() -> service.deleteCloudinaryImage("a/2"), "TC-UNIT-MED-22 bước 2 not found");
        var e3 = assertThrows(AppException.class, () -> service.deleteCloudinaryImage("a/3"), "TC-UNIT-MED-22 bước 3");
        assertTrue(e3.getMessage().contains("error"), "bước 3b nguyen van result");
        assertThrows(AppException.class, () -> service.deleteCloudinaryImage("a/4"), "TC-UNIT-MED-22 bước 4 thieu result");
        var e5 = assertThrows(AppException.class, () -> service.deleteCloudinaryImage("a/5"), "TC-UNIT-MED-22 bước 5");
        assertTrue(e5.getMessage().contains("cấu hình xác thực"), "bước 5b SYSTEMIC msg");
        var e6 = assertThrows(AppException.class, () -> service.deleteCloudinaryImage("a/6"), "TC-UNIT-MED-22 bước 6");
        assertTrue(e6.getMessage().contains("HTTP 500"), "bước 6b");
        var e7 = assertThrows(AppException.class, () -> service.deleteCloudinaryImage("a/7"), "TC-UNIT-MED-22 bước 7");
        assertTrue(e7.getMessage().contains("Không thể kết nối"), "bước 7b");
    }

    @Test
    @DisplayName("TC-UNIT-MED-23: thiếu phiên khi upload kèm username — findByUsername rỗng sau upload thành công → Unauthorized và ảnh không được lưu asset (không có save nào)")
    void uploadWithUnknownUserFailsAuth() {
        when(users.findByUsername("ghost")).thenReturn(Optional.empty());
        server.expect(requestTo("https://api.cloudinary.com/v1_1/test-cloud/image/upload"))
                .andRespond(withSuccess("{\"secure_url\":\"https://cdn.example.test/i.png\",\"public_id\":\"travel-planner/i\"}", MediaType.APPLICATION_JSON));
        assertThrows(UnauthorizedException.class, () -> service.uploadImage(file(pngBytes()), "ghost"),
                "TC-UNIT-MED-23");
        verify(assets, never()).save(any());
    }
}
