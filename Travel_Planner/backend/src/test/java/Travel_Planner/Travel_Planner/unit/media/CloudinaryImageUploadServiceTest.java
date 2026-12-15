package Travel_Planner.Travel_Planner.unit.media;

import Travel_Planner.Travel_Planner.exception.AppException;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.service.impl.CloudinaryImageUploadService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.client.RestClient;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.exception.ForbiddenException;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.MediaType;
import org.mockito.ArgumentCaptor;
import java.util.Optional;

import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CloudinaryImageUploadServiceTest {
    private CloudinaryImageUploadService imageUploadService;

    @BeforeEach
    void setUp() {
        imageUploadService = new CloudinaryImageUploadService(
                RestClient.builder(),
                "",
                "",
                ""
        );
    }

    @Test
    void rejectsEmptyUpload() {
        MockMultipartFile file = new MockMultipartFile("file", "empty.png", "image/png", new byte[0]);

        assertThrows(BadRequestException.class, () -> imageUploadService.uploadImage(file));
    }

    @Test
    void rejectsUnsupportedFileSignature() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "image.svg",
                "image/svg+xml",
                "<svg></svg>".getBytes()
        );

        assertThrows(BadRequestException.class, () -> imageUploadService.uploadImage(file));
    }

    @Test
    void rejectsFilesLargerThanFiveMiB() {
        byte[] bytes = new byte[5 * 1024 * 1024 + 1];
        bytes[0] = (byte) 0x89;
        bytes[1] = 0x50;
        bytes[2] = 0x4E;
        bytes[3] = 0x47;
        bytes[4] = 0x0D;
        bytes[5] = 0x0A;
        bytes[6] = 0x1A;
        bytes[7] = 0x0A;
        MockMultipartFile file = new MockMultipartFile("file", "large.png", "image/png", bytes);

        AppException exception = assertThrows(
                AppException.class,
                () -> imageUploadService.uploadImage(file)
        );
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
    }

    @Test
    void reportsMissingCloudinaryConfigurationWithoutSendingFile() {
        byte[] pngSignature = {
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
        };
        MockMultipartFile file = new MockMultipartFile("file", "image.png", "image/png", pngSignature);

        AppException exception = assertThrows(
                AppException.class,
                () -> imageUploadService.uploadImage(file)
        );
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exception.getStatus());
    }

    @Nested
    class ProviderOperations {
        MockRestServiceServer server;
        UserRepository users;
        MediaAssetRepository assets;
        CloudinaryImageUploadService service;
        User actor;

        @BeforeEach
        void configureMockHttpBoundary() {
            var builder = RestClient.builder();
            server = MockRestServiceServer.bindTo(builder).build();
            // Preserve the in-memory request factory when production configures network timeouts.
            var offlineBuilder = spy(builder);
            doReturn(offlineBuilder).when(offlineBuilder).requestFactory(any(ClientHttpRequestFactory.class));
            users = mock(UserRepository.class);
            assets = mock(MediaAssetRepository.class);
            service = new CloudinaryImageUploadService(offlineBuilder, "test-cloud", "test-key", "test-secret", users, assets);
            actor = User.builder().userId(7).username("actor").status(UserStatus.ACTIVE).build();
            when(users.findByUsername("actor")).thenReturn(Optional.of(actor));
            when(assets.save(any())).thenAnswer(call -> {
                MediaAsset asset = call.getArgument(0);
                asset.setMediaAssetId(42L);
                return asset;
            });
        }

        MockMultipartFile png() {
            return new MockMultipartFile("file", "untrusted.exe", "application/octet-stream",
                    new byte[]{(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a});
        }

        void uploadResponse() {
            server.expect(requestTo("https://api.cloudinary.com/v1_1/test-cloud/image/upload"))
                    .andExpect(method(org.springframework.http.HttpMethod.POST))
                    .andExpect(content().contentTypeCompatibleWith(MediaType.MULTIPART_FORM_DATA))
                    .andRespond(withSuccess("{\"secure_url\":\"https://cdn.example.test/image.png\",\"public_id\":\"travel-planner/image\"}", MediaType.APPLICATION_JSON));
        }

        @Test
        void uploadUsesDetectedSignatureAndPersistsUnattachedAssetForUploader() {
            uploadResponse();
            var response = service.uploadImage(png(), "actor");
            assertEquals(42L, response.mediaAssetId());
            assertEquals("https://cdn.example.test/image.png", response.secureUrl());
            var capture = ArgumentCaptor.forClass(MediaAsset.class);
            verify(assets).save(capture.capture());
            assertEquals(actor, capture.getValue().getUploadedBy());
            assertEquals(MediaAssetStatus.UNATTACHED, capture.getValue().getStatus());
            assertEquals("travel-planner/image", capture.getValue().getCloudinaryPublicId());
            assertEquals("IMAGE", capture.getValue().getMediaType());
            server.verify();
        }

        @Test
        void persistenceFailureCompensatesRemoteUploadAndPreservesServerFailure() {
            uploadResponse();
            server.expect(requestTo("https://api.cloudinary.com/v1_1/test-cloud/image/destroy"))
                    .andExpect(content().string(org.hamcrest.Matchers.containsString("travel-planner/image")))
                    .andRespond(withSuccess("{\"result\":\"ok\"}", MediaType.APPLICATION_JSON));
            doThrow(new org.springframework.dao.DataIntegrityViolationException("storage unavailable")).when(assets).save(any());
            assertEquals(HttpStatus.INTERNAL_SERVER_ERROR,
                    assertThrows(AppException.class, () -> service.uploadImage(png(), "actor")).getStatus());
            server.verify();
        }

        @Test
        void bannedUploaderTriggersCompensatingDeleteWithoutCreatingAsset() {
            actor.setStatus(UserStatus.BANNED);
            uploadResponse();
            server.expect(requestTo("https://api.cloudinary.com/v1_1/test-cloud/image/destroy"))
                    .andRespond(withSuccess("{\"result\":\"not found\"}", MediaType.APPLICATION_JSON));
            assertThrows(ForbiddenException.class, () -> service.uploadImage(png(), "actor"));
            verifyNoInteractions(assets);
            server.verify();
        }

        @ParameterizedTest
        @ValueSource(ints = {400, 401, 429, 500})
        void providerHttpFailuresDoNotPersistAsset(int code) {
            server.expect(anything()).andRespond(withStatus(HttpStatus.valueOf(code)));
            assertEquals(HttpStatus.BAD_GATEWAY,
                    assertThrows(AppException.class, () -> service.uploadImage(png(), "actor")).getStatus());
            verifyNoInteractions(users, assets);
            server.verify();
        }

        @ParameterizedTest
        @ValueSource(strings = {"{}", "{\"secure_url\":\"http://insecure.test/a\"}", "null"})
        void malformedProviderResultDoesNotCreateAsset(String body) {
            server.expect(anything()).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
            assertEquals(HttpStatus.BAD_GATEWAY,
                    assertThrows(AppException.class, () -> service.uploadImage(png(), "actor")).getStatus());
            verifyNoInteractions(users, assets);
            server.verify();
        }

        @Test
        void deletionIgnoresBlankIdsAndReportsProviderRejection() {
            service.deleteCloudinaryImage(null);
            service.deleteCloudinaryImage(" ");
            server.expect(anything()).andRespond(withSuccess("{\"result\":\"error\"}", MediaType.APPLICATION_JSON));
            assertEquals(HttpStatus.BAD_GATEWAY, assertThrows(AppException.class,
                    () -> service.deleteCloudinaryImage("travel-planner/image")).getStatus());
            server.verify();
        }

        @ParameterizedTest
        @ValueSource(ints = {401, 500})
        void deleteMapsAuthenticationAndRemoteFailure(int code) {
            server.expect(anything()).andRespond(withStatus(HttpStatus.valueOf(code)));
            assertEquals(code == 401 ? HttpStatus.UNAUTHORIZED : HttpStatus.BAD_GATEWAY,
                    assertThrows(AppException.class, () -> service.deleteCloudinaryImage("image")).getStatus());
            server.verify();
        }
    }
}
