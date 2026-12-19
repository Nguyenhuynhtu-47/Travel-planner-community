package Travel_Planner.Travel_Planner.integration.admin;

import Travel_Planner.Travel_Planner.model.AdministrativeArea;
import Travel_Planner.Travel_Planner.model.enums.AdministrativeAreaStatus;
import Travel_Planner.Travel_Planner.model.enums.AdministrativeAreaType;
import Travel_Planner.Travel_Planner.repository.AdministrativeAreaRepository;
import Travel_Planner.Travel_Planner.seeder.AdministrativeAreaSeeder.CommuneSourceDto;
import Travel_Planner.Travel_Planner.seeder.AdministrativeAreaSeeder.ProvinceSourceDto;
import Travel_Planner.Travel_Planner.seeder.AdministrativeAreaSeeder;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Connection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
@Transactional
class AdministrativeAreaRepositoryIT {

    @Autowired
    private AdministrativeAreaRepository repository;

    @Test
    @DisplayName("TC-INT-ADM-17: Verify official code unique constraint enforces no duplicate codes")
    void testOfficialCodeUniqueness() {
        AdministrativeArea a1 = AdministrativeArea.builder()
                .code("TEST_01")
                .name("Tỉnh Thử Nghiệm 1")
                .areaType(AdministrativeAreaType.PROVINCE)
                .status(AdministrativeAreaStatus.ACTIVE)
                .build();
        repository.saveAndFlush(a1);

        AdministrativeArea a2 = AdministrativeArea.builder()
                .code("TEST_01")
                .name("Tỉnh Thử Nghiệm Trùng Mã")
                .areaType(AdministrativeAreaType.PROVINCE)
                .status(AdministrativeAreaStatus.ACTIVE)
                .build();

        assertThrows(DataIntegrityViolationException.class, () -> {
            repository.saveAndFlush(a2);
        }, "Duplicate official code must violate unique constraint");
    }

    @Test
    @DisplayName("TC-INT-ADM-18: Verify entity mapping and automatic normalized_name generation")
    void testEntityMappingAndLifecycleHooks() {
        AdministrativeArea area = AdministrativeArea.builder()
                .code("TEST_HN")
                .name("Thành phố Hà Nội")
                .areaType(AdministrativeAreaType.CENTRAL_CITY)
                .status(AdministrativeAreaStatus.ACTIVE)
                .build();

        AdministrativeArea saved = repository.saveAndFlush(area);

        assertNotNull(saved.getAreaId(), "Generated area_id must not be null");
        assertEquals("thanh pho ha noi", saved.getNormalizedName(), "Lifecycle hook must normalize name");
        assertNotNull(saved.getCreatedAt(), "createdAt must be set");
        assertNotNull(saved.getUpdatedAt(), "updatedAt must be set");
        assertEquals(AdministrativeAreaType.CENTRAL_CITY, saved.getAreaType());
        assertTrue(saved.getAreaType().isProvinceLevel(), "CENTRAL_CITY must be province level");
        assertFalse(saved.getAreaType().isCommuneLevel(), "CENTRAL_CITY must not be commune level");
    }

    @Test
    @DisplayName("TC-INT-ADM-19: Verify 2-tier parent-child relationship (Province -> Commune)")
    void testParentChildRelationship() {
        // Create Province
        AdministrativeArea province = repository.saveAndFlush(AdministrativeArea.builder()
                .code("TEST_SG")
                .name("Thành phố Hồ Chí Minh")
                .areaType(AdministrativeAreaType.CENTRAL_CITY)
                .status(AdministrativeAreaStatus.ACTIVE)
                .build());

        // Create Commune referencing Province directly
        AdministrativeArea ward = AdministrativeArea.builder()
                .code("TEST_BN")
                .name("Phường Bến Nghé")
                .areaType(AdministrativeAreaType.WARD)
                .parent(province)
                .status(AdministrativeAreaStatus.ACTIVE)
                .build();

        AdministrativeArea savedWard = repository.saveAndFlush(ward);

        assertNotNull(savedWard.getParent(), "Commune must have parent");
        assertEquals("TEST_SG", savedWard.getParent().getCode(), "Parent code must match province");
        assertEquals("Thành phố Hồ Chí Minh", savedWard.getParent().getName());
        assertTrue(savedWard.getAreaType().isCommuneLevel(), "WARD must be commune level");
    }

    @Test
    @DisplayName("TC-INT-ADM-20: Verify queries by code and parent code")
    void testFindByCodeAndParentCode() {
        AdministrativeArea prov = repository.saveAndFlush(AdministrativeArea.builder()
                .code("TEST_DN")
                .name("Thành phố Đà Nẵng")
                .areaType(AdministrativeAreaType.CENTRAL_CITY)
                .status(AdministrativeAreaStatus.ACTIVE)
                .build());

        repository.saveAndFlush(AdministrativeArea.builder()
                .code("TEST_HC1")
                .name("Phường Hải Châu 1")
                .areaType(AdministrativeAreaType.WARD)
                .parent(prov)
                .status(AdministrativeAreaStatus.ACTIVE)
                .build());

        repository.saveAndFlush(AdministrativeArea.builder()
                .code("TEST_HC2")
                .name("Phường Hải Châu 2")
                .areaType(AdministrativeAreaType.WARD)
                .parent(prov)
                .status(AdministrativeAreaStatus.ACTIVE)
                .build());

        Optional<AdministrativeArea> foundProv = repository.findByCode("TEST_DN");
        assertTrue(foundProv.isPresent());
        assertEquals("Thành phố Đà Nẵng", foundProv.get().getName());

        List<AdministrativeArea> children = repository.findByParent_CodeAndStatusOrderByCodeAsc("TEST_DN", AdministrativeAreaStatus.ACTIVE);
        assertEquals(2, children.size(), "Must find exactly 2 children for parent");
        assertEquals("TEST_HC1", children.get(0).getCode());
        assertEquals("TEST_HC2", children.get(1).getCode());
    }

    @Test
    @DisplayName("TC-INT-ADM-21: Verify searchByNormalizedNameWithParent disambiguates duplicate names across provinces")
    void testSearchDisambiguation() {
        AdministrativeArea prov1 = repository.saveAndFlush(AdministrativeArea.builder()
                .code("TEST_P1")
                .name("Tỉnh An Giang")
                .areaType(AdministrativeAreaType.PROVINCE)
                .status(AdministrativeAreaStatus.ACTIVE)
                .build());

        AdministrativeArea prov2 = repository.saveAndFlush(AdministrativeArea.builder()
                .code("TEST_P2")
                .name("Tỉnh Tiền Giang")
                .areaType(AdministrativeAreaType.PROVINCE)
                .status(AdministrativeAreaStatus.ACTIVE)
                .build());

        repository.saveAndFlush(AdministrativeArea.builder()
                .code("TEST_CT1")
                .name("Xã Châu Thành")
                .areaType(AdministrativeAreaType.COMMUNE)
                .parent(prov1)
                .status(AdministrativeAreaStatus.ACTIVE)
                .build());

        repository.saveAndFlush(AdministrativeArea.builder()
                .code("TEST_CT2")
                .name("Xã Châu Thành")
                .areaType(AdministrativeAreaType.COMMUNE)
                .parent(prov2)
                .status(AdministrativeAreaStatus.ACTIVE)
                .build());

        List<AdministrativeArea> results = repository.searchByNormalizedNameWithParent(
                "chau thanh", "xa chau thanh", "xa chau thanh%", AdministrativeAreaStatus.ACTIVE, PageRequest.of(0, 10));

        assertTrue(results.size() >= 2, "Must return both Châu Thành instances");
        assertTrue(results.stream().anyMatch(r -> r.getParent() != null && "Tỉnh An Giang".equals(r.getParent().getName())));
        assertTrue(results.stream().anyMatch(r -> r.getParent() != null && "Tỉnh Tiền Giang".equals(r.getParent().getName())));
    }
}

@org.junit.jupiter.api.Tag("mysql-integration")
@SpringBootTest
class AdministrativeAreaSeederIT {

    @Autowired
    private AdministrativeAreaSeeder migrationRunner;

    @Autowired
    private AdministrativeAreaRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("TC-INT-ADM-22: Verify full official dataset imports 34 provinces and 3,321 communes")
    void testMigrationAndImport_ImportsAllProvincesAndCommunes() throws Exception {
        migrationRunner.migrateAndImport();

        long provinceCount = repository.countByAreaTypeIn(
                List.of(AdministrativeAreaType.PROVINCE, AdministrativeAreaType.CENTRAL_CITY));
        long communeCount = repository.countByParentIsNotNull();

        assertEquals(34, provinceCount, "Must have exactly 34 official province-level units");
        assertEquals(3321, communeCount, "Must have exactly 3,321 official commune-level units");
        assertEquals(3355, repository.count(), "Total administrative areas must equal 3,355");

        // Verify known units exist with valid parent
        AdministrativeArea hcm = repository.findByCode("79").orElseThrow();
        assertEquals("Thành phố Hồ Chí Minh", hcm.getName());
        assertEquals(AdministrativeAreaType.CENTRAL_CITY, hcm.getAreaType());
        assertNull(hcm.getParent(), "Province-level unit must have parent = null");

        AdministrativeArea hn = repository.findByCode("01").orElseThrow();
        assertEquals("Thành phố Hà Nội", hn.getName());
        assertEquals(AdministrativeAreaType.CENTRAL_CITY, hn.getAreaType());
        assertNull(hn.getParent());

        // Check Ba Đình commune
        AdministrativeArea sampleCommune = repository.findByCodeWithParent("00004").orElseThrow();
        assertNotNull(sampleCommune.getParent(), "Commune must have parent province");
        assertEquals("01", sampleCommune.getParent().getCode(), "Parent code must be 01 (Hà Nội)");
        assertEquals("Phường Ba Đình", sampleCommune.getName(), "Sample commune name must match Ba Đình");
        assertTrue(sampleCommune.getAreaType().isCommuneLevel(), "Must be commune level");
    }

    @Test
    @DisplayName("TC-INT-ADM-23: Verify official subdivision distribution matches Decree 388 (709 Wards, 2,599 Communes, 13 Special Zones)")
    void testOfficialSubdivisionDistribution_matchesDecree388() throws Exception {
        migrationRunner.migrateAndImport();

        long wardCount = repository.countByAreaType(AdministrativeAreaType.WARD);
        long communeCount = repository.countByAreaType(AdministrativeAreaType.COMMUNE);
        long specialZoneCount = repository.countByAreaType(AdministrativeAreaType.SPECIAL_ZONE);
        long provinceCount = repository.countByAreaType(AdministrativeAreaType.PROVINCE);
        long centralCityCount = repository.countByAreaType(AdministrativeAreaType.CENTRAL_CITY);

        assertEquals(709, wardCount, "Must have exactly 709 wards (Phường)");
        assertEquals(2599, communeCount, "Must have exactly 2,599 communes (Xã)");
        assertEquals(13, specialZoneCount, "Must have exactly 13 island special zones (Đặc khu)");
        assertEquals(25, provinceCount, "Must have exactly 25 provinces (Tỉnh)");
        assertEquals(9, centralCityCount, "Must have exactly 9 centrally-governed cities (Thành phố trực thuộc TW)");
        assertEquals(3321, wardCount + communeCount + specialZoneCount, "Commune-level total must be 3,321");
        assertEquals(34, provinceCount + centralCityCount, "Province-level total must be 34");
    }

    @Test
    @DisplayName("TC-INT-ADM-24: Critical Mapping Tests: Hanoi, HCMC, and Island Special Zones")
    void testCriticalMappings_HanoiHcmcAndSpecialZones() throws Exception {
        migrationRunner.migrateAndImport();

        // 1. Hanoi critical mappings
        AdministrativeArea baDinh = repository.findByCodeWithParent("00004").orElseThrow();
        assertEquals("Phường Ba Đình", baDinh.getName());
        assertEquals(AdministrativeAreaType.WARD, baDinh.getAreaType());
        assertEquals("01", baDinh.getParent().getCode());

        AdministrativeArea ngocHa = repository.findByCodeWithParent("00008").orElseThrow();
        assertEquals("Phường Ngọc Hà", ngocHa.getName());
        assertEquals(AdministrativeAreaType.WARD, ngocHa.getAreaType());
        assertEquals("01", ngocHa.getParent().getCode());

        // 2. HCMC critical mappings
        AdministrativeArea saiGon = repository.findByCodeWithParent("26740").orElseThrow();
        assertEquals("Phường Sài Gòn", saiGon.getName());
        assertEquals(AdministrativeAreaType.WARD, saiGon.getAreaType());
        assertEquals("79", saiGon.getParent().getCode());

        AdministrativeArea benThanh = repository.findByCodeWithParent("26743").orElseThrow();
        assertEquals("Phường Bến Thành", benThanh.getName());
        assertEquals(AdministrativeAreaType.WARD, benThanh.getAreaType());
        assertEquals("79", benThanh.getParent().getCode());

        AdministrativeArea tanDinh = repository.findByCodeWithParent("26737").orElseThrow();
        assertEquals("Phường Tân Định", tanDinh.getName());
        assertEquals(AdministrativeAreaType.WARD, tanDinh.getAreaType());
        assertEquals("79", tanDinh.getParent().getCode());

        AdministrativeArea cauOngLanh = repository.findByCodeWithParent("26758").orElseThrow();
        assertEquals("Phường Cầu Ông Lãnh", cauOngLanh.getName());
        assertEquals(AdministrativeAreaType.WARD, cauOngLanh.getAreaType());
        assertEquals("79", cauOngLanh.getParent().getCode());

        // 3. Special Zones and parent provinces under Resolution 202/2025/QH15
        // Phú Quý -> Lâm Đồng (68)
        AdministrativeArea phuQuy = repository.findByCodeWithParent("23272").orElseThrow();
        assertEquals("Đặc khu Phú Quý", phuQuy.getName());
        assertEquals(AdministrativeAreaType.SPECIAL_ZONE, phuQuy.getAreaType());
        assertEquals("68", phuQuy.getParent().getCode(), "Phú Quý must belong to Lâm Đồng (68)");
        assertEquals("Tỉnh Lâm Đồng", phuQuy.getParent().getName());

        // Côn Đảo -> TP. Hồ Chí Minh (79)
        AdministrativeArea conDao = repository.findByCodeWithParent("26732").orElseThrow();
        assertEquals("Đặc khu Côn Đảo", conDao.getName());
        assertEquals(AdministrativeAreaType.SPECIAL_ZONE, conDao.getAreaType());
        assertEquals("79", conDao.getParent().getCode(), "Côn Đảo must belong to TP. Hồ Chí Minh (79)");

        // Phú Quốc, Thổ Châu, Kiên Hải -> An Giang (91)
        AdministrativeArea phuQuoc = repository.findByCodeWithParent("31078").orElseThrow();
        assertEquals("Đặc khu Phú Quốc", phuQuoc.getName());
        assertEquals(AdministrativeAreaType.SPECIAL_ZONE, phuQuoc.getAreaType());
        assertEquals("91", phuQuoc.getParent().getCode(), "Phú Quốc must belong to An Giang (91)");

        AdministrativeArea thoChau = repository.findByCodeWithParent("31105").orElseThrow();
        assertEquals("Đặc khu Thổ Châu", thoChau.getName());
        assertEquals(AdministrativeAreaType.SPECIAL_ZONE, thoChau.getAreaType());
        assertEquals("91", thoChau.getParent().getCode(), "Thổ Châu must belong to An Giang (91)");

        AdministrativeArea kienHai = repository.findByCodeWithParent("31108").orElseThrow();
        assertEquals("Đặc khu Kiên Hải", kienHai.getName());
        assertEquals(AdministrativeAreaType.SPECIAL_ZONE, kienHai.getAreaType());
        assertEquals("91", kienHai.getParent().getCode(), "Kiên Hải must belong to An Giang (91)");

        // Remaining Special Zones
        Map<String, String> expectedSpecialZones = Map.of(
                "06994", "22", // Vân Đồn -> Quảng Ninh
                "07192", "22", // Cô Tô -> Quảng Ninh
                "11914", "31", // Cát Hải -> Hải Phòng
                "11948", "31", // Bạch Long Vĩ -> Hải Phòng
                "19742", "44", // Cồn Cỏ -> Quảng Trị
                "20333", "48", // Hoàng Sa -> Đà Nẵng
                "21548", "51", // Lý Sơn -> Quảng Ngãi
                "22736", "56"  // Trường Sa -> Khánh Hoà
        );
        for (Map.Entry<String, String> entry : expectedSpecialZones.entrySet()) {
            AdministrativeArea zone = repository.findByCodeWithParent(entry.getKey()).orElseThrow();
            assertEquals(AdministrativeAreaType.SPECIAL_ZONE, zone.getAreaType());
            assertEquals(entry.getValue(), zone.getParent().getCode(),
                    "Special zone " + zone.getName() + " must have parent " + entry.getValue());
        }

        // 4. Check 34 provinces names consistency (Tỉnh vs Thành phố trực thuộc Trung ương)
        AdministrativeArea quangNinh = repository.findByCode("22").orElseThrow();
        assertEquals("Thành phố Quảng Ninh", quangNinh.getName());
        assertEquals(AdministrativeAreaType.CENTRAL_CITY, quangNinh.getAreaType());

        AdministrativeArea bacNinh = repository.findByCode("24").orElseThrow();
        assertEquals("Thành phố Bắc Ninh", bacNinh.getName());
        assertEquals(AdministrativeAreaType.CENTRAL_CITY, bacNinh.getAreaType());

        AdministrativeArea dongNai = repository.findByCode("75").orElseThrow();
        assertEquals("Thành phố Đồng Nai", dongNai.getName());
        assertEquals(AdministrativeAreaType.CENTRAL_CITY, dongNai.getAreaType());
    }

    @Test
    @DisplayName("TC-INT-ADM-25: Verify system detects direct DB tampering of a unit name without metadata change")
    void testDetectsDatabaseCorruption_WhenNameDirectlyModifiedInDbWithoutMetadataChange() throws Exception {
        migrationRunner.migrateAndImport();

        try (Connection conn = jdbcTemplate.getDataSource().getConnection()) {
            // Confirm catalog is initially up-to-date
            assertTrue(migrationRunner.isCatalogUpToDate(conn, 34, 3321), "Catalog should initially be up-to-date");

            // Tamper directly with a name in MySQL without modifying metadata table
            jdbcTemplate.update("UPDATE administrative_areas SET name = 'Phường Ba Đình Bị Sửa' WHERE code = '00004'");

            // isCatalogUpToDate MUST detect the checksum discrepancy
            boolean upToDateAfterTamper = migrationRunner.isCatalogUpToDate(conn, 34, 3321);
            assertFalse(upToDateAfterTamper, "Validator must detect direct DB name tampering even when count & metadata match");
        }

        // Re-running migration repairs the tampered record
        migrationRunner.migrateAndImport();

        try (Connection conn = jdbcTemplate.getDataSource().getConnection()) {
            AdministrativeArea restored = repository.findByCode("00004").orElseThrow();
            assertEquals("Phường Ba Đình", restored.getName(), "Runner reconciliation must restore official name");
            assertTrue(migrationRunner.isCatalogUpToDate(conn, 34, 3321), "Catalog must be up-to-date after repair");
        }
    }

    @Test
    @DisplayName("TC-INT-ADM-26: Verify system detects direct DB tampering of a parent_id without metadata change")
    void testDetectsDatabaseCorruption_WhenParentDirectlyModifiedInDbWithoutMetadataChange() throws Exception {
        migrationRunner.migrateAndImport();

        try (Connection conn = jdbcTemplate.getDataSource().getConnection()) {
            assertTrue(migrationRunner.isCatalogUpToDate(conn, 34, 3321));

            // Tamper parent_id of Phú Quý (point to TP.HCM area_id instead of Lâm Đồng)
            Long hcmAreaId = repository.findByCode("79").orElseThrow().getAreaId();
            jdbcTemplate.update("UPDATE administrative_areas SET parent_id = ? WHERE code = '23272'", hcmAreaId);

            // Validator must catch parent discrepancy
            boolean upToDate = migrationRunner.isCatalogUpToDate(conn, 34, 3321);
            assertFalse(upToDate, "Validator must detect parent mismatch");
        }

        // Repair via runner
        migrationRunner.migrateAndImport();
        AdministrativeArea restored = repository.findByCodeWithParent("23272").orElseThrow();
        assertEquals("68", restored.getParent().getCode(), "Parent must be restored to Lâm Đồng (68)");
    }

    @Test
    @DisplayName("TC-INT-ADM-27: Administrative seeding uses the disabled test seed gate and creates no metadata table")
    void testDefaultDisabledAndNoMetadataTableCreated() throws Exception {
        assertFalse(migrationRunner.isSeedEnabled(), "Automatic seeding must remain disabled in the test profile");

        migrationRunner.migrateAndImport();

        Integer metaTableCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = 'administrative_catalog_metadata'",
                Integer.class
        );
        assertEquals(0, metaTableCount, "administrative_catalog_metadata table must not be created");

        try (Connection conn = jdbcTemplate.getDataSource().getConnection()) {
            assertTrue(migrationRunner.isCatalogUpToDate(conn, 34, 3321),
                    "Runner must verify catalog directly against administrative_areas");
        }
    }





    @Test
    @DisplayName("TC-INT-ADM-28: Verify repeated import executions are completely idempotent")
    void testMigrationRunner_IsIdempotentOnRepeatedExecutions() throws Exception {
        // 1. Initial import
        migrationRunner.migrateAndImport();
        long initialTotal = repository.count();
        Long hcmAreaId = repository.findByCode("79").orElseThrow().getAreaId();

        // 2. Re-run migration simulating multiple server restarts
        assertDoesNotThrow(() -> migrationRunner.migrateAndImport(),
                "Re-running migration must not throw exceptions");

        // 3. Verify counts and internal IDs remain exactly preserved
        long postTotal = repository.count();
        assertEquals(initialTotal, postTotal, "Total record count must not change on re-import");

        Long postHcmAreaId = repository.findByCode("79").orElseThrow().getAreaId();
        assertEquals(hcmAreaId, postHcmAreaId, "Internal area_id must remain stable on re-import");
    }







    @Test
    @DisplayName("TC-INT-ADM-29: Verify MySQL advisory lock acquisition and release behavior")
    void testAdvisoryLockAcquisitionAndRelease() throws Exception {
        try (Connection conn = jdbcTemplate.getDataSource().getConnection()) {
            boolean acquired = migrationRunner.acquireAdvisoryLock(conn);
            assertTrue(acquired, "Must successfully acquire advisory lock");

            // Release lock
            assertDoesNotThrow(() -> migrationRunner.releaseAdvisoryLock(conn));
        }
    }

    @Test
    @DisplayName("TC-INT-ADM-30: Verify concurrency: two connections competing for advisory lock timeout and succeed sequentially")
    void testAdvisoryLock_TwoConnections_SecondConnectionBlocksOrTimesOut() throws Exception {
        try (Connection conn1 = jdbcTemplate.getDataSource().getConnection();
             Connection conn2 = jdbcTemplate.getDataSource().getConnection()) {

            try {
                // Conn1 acquires lock
                boolean acquired1 = migrationRunner.acquireAdvisoryLock(conn1);
                assertTrue(acquired1, "Connection 1 must acquire advisory lock");

                // Conn2 attempts to acquire same lock with short timeout (1s) -> should fail (return 0)
                try (java.sql.PreparedStatement ps = conn2.prepareStatement("SELECT GET_LOCK('" + AdministrativeAreaSeeder.MIGRATION_LOCK + "', 1)")) {
                    try (java.sql.ResultSet rs = ps.executeQuery()) {
                        assertTrue(rs.next());
                        int lockResult = rs.getInt(1);
                        assertEquals(0, lockResult, "Connection 2 must time out while Connection 1 holds lock");
                    }
                }

                // Conn1 releases lock
                migrationRunner.releaseAdvisoryLock(conn1);

                // Conn2 attempts again -> should succeed
                boolean acquired2 = migrationRunner.acquireAdvisoryLock(conn2);
                assertTrue(acquired2, "Connection 2 must acquire lock after Connection 1 releases it");
                migrationRunner.releaseAdvisoryLock(conn2);
            } finally {
                migrationRunner.releaseAdvisoryLock(conn1);
                migrationRunner.releaseAdvisoryLock(conn2);
            }
        }
    }

    @Test
    @DisplayName("TC-INT-ADM-31: Simulate Section 7.1 DB corruption: UPDATE province 24 name to 'Thành phố Bắc Ninh Sửa' and verify detection & restoration")
    void testDatabaseCorruption_TamperProvinceNameAndVerifyRejectionAndRestoration() throws Exception {
        migrationRunner.migrateAndImport();

        try (Connection conn = jdbcTemplate.getDataSource().getConnection()) {
            assertTrue(migrationRunner.isCatalogUpToDate(conn, 34, 3321));

            // Section 7.1 simulation: Directly tamper province 24 in database
            jdbcTemplate.update("UPDATE administrative_areas SET name = 'Thành phố Bắc Ninh Sửa' WHERE code = '24'");

            // Catalog check must immediately detect the discrepancy
            boolean upToDate = migrationRunner.isCatalogUpToDate(conn, 34, 3321);
            assertFalse(upToDate, "Runner must detect discrepancy on tampered province name");
        }

        // Re-run migrationRunner.migrateAndImport() to restore official data
        migrationRunner.migrateAndImport();

        try (Connection conn = jdbcTemplate.getDataSource().getConnection()) {
            AdministrativeArea restored = repository.findByCode("24").orElseThrow();
            assertEquals("Thành phố Bắc Ninh", restored.getName(), "Name must be restored to official 'Thành phố Bắc Ninh'");
            assertTrue(migrationRunner.isCatalogUpToDate(conn, 34, 3321), "Catalog must be up to date after restoration");
        }
    }

    @Test
    @DisplayName("TC-INT-ADM-32: Verify concurrency: two independent runner instances executing concurrently across threads")
    void testTwoIndependentRunners_ConcurrentExecution_OneAcquiresAndOtherWaitsOrBypasses() throws Exception {
        AdministrativeAreaSeeder runner1 = new AdministrativeAreaSeeder(
                jdbcTemplate.getDataSource(), objectMapper, migrationRunner.getValidator());
        AdministrativeAreaSeeder runner2 = new AdministrativeAreaSeeder(
                jdbcTemplate.getDataSource(), objectMapper, migrationRunner.getValidator());

        java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        java.util.concurrent.CountDownLatch readyLatch = new java.util.concurrent.CountDownLatch(2);
        java.util.concurrent.CountDownLatch startLatch = new java.util.concurrent.CountDownLatch(1);

        java.util.concurrent.Future<?> f1 = executor.submit(() -> {
            readyLatch.countDown();
            try {
                startLatch.await();
                runner1.migrateAndImport();
            } catch (Exception e) {
                throw new RuntimeException("Runner 1 failed", e);
            }
        });

        java.util.concurrent.Future<?> f2 = executor.submit(() -> {
            readyLatch.countDown();
            try {
                startLatch.await();
                runner2.migrateAndImport();
            } catch (Exception e) {
                throw new RuntimeException("Runner 2 failed", e);
            }
        });

        readyLatch.await(5, java.util.concurrent.TimeUnit.SECONDS);
        startLatch.countDown(); // fire simultaneously

        assertDoesNotThrow(() -> {
            f1.get(60, java.util.concurrent.TimeUnit.SECONDS);
            f2.get(60, java.util.concurrent.TimeUnit.SECONDS);
        }, "Both concurrent runners must complete cleanly without throwing exceptions");

        executor.shutdown();

        // Verify database is completely intact after concurrent runs
        try (Connection conn = jdbcTemplate.getDataSource().getConnection()) {
            assertTrue(migrationRunner.isCatalogUpToDate(conn, 34, 3321),
                    "Catalog must be fully up-to-date after concurrent runners finish");
        }
    }
}
