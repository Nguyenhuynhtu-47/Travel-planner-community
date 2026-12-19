package Travel_Planner.Travel_Planner.unit.service.media;

import Travel_Planner.Travel_Planner.exception.AppException;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.ForbiddenException;
import Travel_Planner.Travel_Planner.model.*;
import Travel_Planner.Travel_Planner.model.MediaAsset;
import Travel_Planner.Travel_Planner.model.enums.*;
import Travel_Planner.Travel_Planner.model.enums.MediaAssetStatus;
import Travel_Planner.Travel_Planner.repository.*;
import Travel_Planner.Travel_Planner.repository.MediaAssetRepository;
import Travel_Planner.Travel_Planner.service.ImageUploadService;
import Travel_Planner.Travel_Planner.service.impl.CloudinaryImageUploadService;
import Travel_Planner.Travel_Planner.service.impl.MediaCleanupService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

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
    @DisplayName("TC-UNIT-MED-01: rejects empty upload")
    void rejectsEmptyUpload() {
        MockMultipartFile file = new MockMultipartFile("file", "empty.png", "image/png", new byte[0]);

        assertThrows(BadRequestException.class, () -> imageUploadService.uploadImage(file));
    }

    @Test
    @DisplayName("TC-UNIT-MED-02: rejects unsupported file signature")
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
    @DisplayName("TC-UNIT-MED-03: rejects files larger than five mi b")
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
    @DisplayName("TC-UNIT-MED-04: reports missing cloudinary configuration without sending file")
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
        @DisplayName("TC-UNIT-MED-05: upload uses detected signature and persists unattached asset for uploader")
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
        @DisplayName("TC-UNIT-MED-06: persistence failure compensates remote upload and preserves server failure")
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
        @DisplayName("TC-UNIT-MED-07: banned uploader triggers compensating delete without creating asset")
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
        @DisplayName("TC-UNIT-MED-08: provider http failures do not persist asset")
        @ValueSource(ints = {400, 401, 429, 500})
        void providerHttpFailuresDoNotPersistAsset(int code) {
            server.expect(anything()).andRespond(withStatus(HttpStatus.valueOf(code)));
            assertEquals(HttpStatus.BAD_GATEWAY,
                    assertThrows(AppException.class, () -> service.uploadImage(png(), "actor")).getStatus());
            verifyNoInteractions(users, assets);
            server.verify();
        }

        @ParameterizedTest
        @DisplayName("TC-UNIT-MED-09: malformed provider result does not create asset")
        @ValueSource(strings = {"{}", "{\"secure_url\":\"http://insecure.test/a\"}", "null"})
        void malformedProviderResultDoesNotCreateAsset(String body) {
            server.expect(anything()).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
            assertEquals(HttpStatus.BAD_GATEWAY,
                    assertThrows(AppException.class, () -> service.uploadImage(png(), "actor")).getStatus());
            verifyNoInteractions(users, assets);
            server.verify();
        }

        @Test
        @DisplayName("TC-UNIT-MED-10: deletion ignores blank ids and reports provider rejection")
        void deletionIgnoresBlankIdsAndReportsProviderRejection() {
            service.deleteCloudinaryImage(null);
            service.deleteCloudinaryImage(" ");
            server.expect(anything()).andRespond(withSuccess("{\"result\":\"error\"}", MediaType.APPLICATION_JSON));
            assertEquals(HttpStatus.BAD_GATEWAY, assertThrows(AppException.class,
                    () -> service.deleteCloudinaryImage("travel-planner/image")).getStatus());
            server.verify();
        }

        @ParameterizedTest
        @DisplayName("TC-UNIT-MED-11: delete maps authentication and remote failure")
        @ValueSource(ints = {401, 500})
        void deleteMapsAuthenticationAndRemoteFailure(int code) {
            server.expect(anything()).andRespond(withStatus(HttpStatus.valueOf(code)));
            assertEquals(code == 401 ? HttpStatus.UNAUTHORIZED : HttpStatus.BAD_GATEWAY,
                    assertThrows(AppException.class, () -> service.deleteCloudinaryImage("image")).getStatus());
            server.verify();
        }
    }
}

@ExtendWith(MockitoExtension.class)
class MediaCleanupServiceTest {
    @Test
    @DisplayName("TC-UNIT-MED-12: scheduled sweep honors disabled gate and contains repository failures")
    void scheduledSweepHonorsDisabledGateAndContainsRepositoryFailures() {
        new MediaCleanupService(mediaAssetRepository, imageUploadService, false).scheduledCleanup();
        verifyNoInteractions(mediaAssetRepository, imageUploadService);
        when(mediaAssetRepository.findCandidateIdsForCleanup(any(), any(), any(), anyInt()))
                .thenThrow(new IllegalStateException("repository unavailable"));
        assertDoesNotThrow(() -> cleanupService.scheduledCleanup());
        verifyNoInteractions(imageUploadService);
    }

    @Test
    @DisplayName("TC-UNIT-MED-13: tripped circuit skips scheduled sweep until explicit reset")
    void trippedCircuitSkipsScheduledSweepUntilExplicitReset() {
        org.springframework.test.util.ReflectionTestUtils.setField(cleanupService, "circuitBreakerTripped", true);
        cleanupService.scheduledCleanup();
        verifyNoInteractions(mediaAssetRepository);
        cleanupService.resetCircuitBreaker();
        assertFalse(cleanupService.isCircuitBreakerTripped());
        when(mediaAssetRepository.findCandidateIdsForCleanup(any(), any(), any(), anyInt())).thenReturn(List.of());
        cleanupService.scheduledCleanup();
        verify(mediaAssetRepository).findCandidateIdsForCleanup(any(), any(), any(), anyInt());
    }


    @Mock
    private MediaAssetRepository mediaAssetRepository;
    @Mock
    private ImageUploadService imageUploadService;

    private MediaCleanupService cleanupService;

    @BeforeEach
    void setUp() {
        cleanupService = new MediaCleanupService(mediaAssetRepository, imageUploadService, true);
    }

    @Test
    @DisplayName("TC-UNIT-MED-14: Cleanup successfully claims candidate assets and updates to DELETED")
    void cleanupOrphanAndDeletedAssets_success() {
        when(mediaAssetRepository.findCandidateIdsForCleanup(any(), any(), any(), anyInt()))
                .thenReturn(List.of(100L));

        MediaAsset asset = MediaAsset.builder()
                .mediaAssetId(100L)
                .cloudinaryPublicId("public_100")
                .status(MediaAssetStatus.DELETING)
                .retryCount(0)
                .build();

        when(mediaAssetRepository.findById(100L)).thenReturn(Optional.of(asset));
        when(mediaAssetRepository.updateCleanedAsset(eq(100L), anyString(), eq(MediaAssetStatus.DELETED), any()))
                .thenReturn(1);

        int processed = cleanupService.cleanupOrphanAndDeletedAssets();

        assertEquals(1, processed);
        verify(mediaAssetRepository).claimBatch(eq(List.of(100L)), eq(MediaAssetStatus.DELETING), anyString(), anyString(), any());
        verify(imageUploadService).deleteCloudinaryImage("public_100");
        verify(mediaAssetRepository).updateCleanedAsset(eq(100L), anyString(), eq(MediaAssetStatus.DELETED), any());
    }

    @Test
    @DisplayName("TC-UNIT-MED-15: Transient error schedules retry with exponential backoff")
    void cleanup_transientError_schedulesRetry() {
        when(mediaAssetRepository.findCandidateIdsForCleanup(any(), any(), any(), anyInt()))
                .thenReturn(List.of(101L));

        MediaAsset asset = MediaAsset.builder()
                .mediaAssetId(101L)
                .cloudinaryPublicId("public_101")
                .status(MediaAssetStatus.DELETING)
                .retryCount(1)
                .build();

        when(mediaAssetRepository.findById(101L)).thenReturn(Optional.of(asset));
        doThrow(new RuntimeException("Cloudinary timeout"))
                .when(imageUploadService).deleteCloudinaryImage("public_101");

        int processed = cleanupService.cleanupOrphanAndDeletedAssets();

        assertEquals(0, processed);
        verify(mediaAssetRepository).recordRetryFailure(eq(101L), anyString(), any(LocalDateTime.class), contains("Cloudinary timeout"), any());
    }

    @Test
    @DisplayName("TC-UNIT-MED-16: Exhausted retries (> 5) transitions to DEAD-LETTER")
    void cleanup_exhaustedRetries_marksDeadLetter() {
        when(mediaAssetRepository.findCandidateIdsForCleanup(any(), any(), any(), anyInt()))
                .thenReturn(List.of(102L));

        MediaAsset asset = MediaAsset.builder()
                .mediaAssetId(102L)
                .cloudinaryPublicId("public_102")
                .status(MediaAssetStatus.DELETING)
                .retryCount(4) // 4 + 1 = 5 (>= MAX_RETRIES)
                .build();

        when(mediaAssetRepository.findById(102L)).thenReturn(Optional.of(asset));
        doThrow(new RuntimeException("Resource corrupted"))
                .when(imageUploadService).deleteCloudinaryImage("public_102");

        int processed = cleanupService.cleanupOrphanAndDeletedAssets();

        assertEquals(0, processed);
        verify(mediaAssetRepository).markDeadLettered(eq(102L), anyString(), contains("Max retry limit reached"), any());
    }

    @Test
    @DisplayName("TC-UNIT-MED-17: Systemic configuration failure (HTTP 401) trips Circuit Breaker without incrementing retry count")
    void cleanup_systemicConfigurationFailure_tripsCircuitBreaker() {
        when(mediaAssetRepository.findCandidateIdsForCleanup(any(), any(), any(), anyInt()))
                .thenReturn(List.of(103L));

        MediaAsset asset = MediaAsset.builder()
                .mediaAssetId(103L)
                .cloudinaryPublicId("public_103")
                .status(MediaAssetStatus.DELETING)
                .retryCount(0)
                .build();

        when(mediaAssetRepository.findById(103L)).thenReturn(Optional.of(asset));
        doThrow(new AppException("Lỗi cấu hình xác thực Cloudinary", HttpStatus.UNAUTHORIZED))
                .when(imageUploadService).deleteCloudinaryImage("public_103");

        int processed = cleanupService.cleanupOrphanAndDeletedAssets();

        assertEquals(0, processed);
        assertTrue(cleanupService.isCircuitBreakerTripped());
        // Retry count should NOT be recorded!
        verify(mediaAssetRepository, never()).recordRetryFailure(anyLong(), anyString(), any(), anyString(), any());
        verify(mediaAssetRepository, never()).markDeadLettered(anyLong(), anyString(), anyString(), any());
    }
}
