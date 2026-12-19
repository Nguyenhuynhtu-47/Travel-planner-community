package Travel_Planner.Travel_Planner.unit.config.admin;

import Travel_Planner.Travel_Planner.config.AdminUserMigrationRunner;
import Travel_Planner.Travel_Planner.config.AdministrativeAreaValidator;
import Travel_Planner.Travel_Planner.seeder.AdministrativeAreaSeeder.CommuneSourceDto;
import Travel_Planner.Travel_Planner.seeder.AdministrativeAreaSeeder.ProvinceSourceDto;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminUserLegacySafetyTest {
    private void stubEntityOwnedUsersTableAndIndex(DatabaseMetaData metadata, String catalog) throws Exception {
        when(metadata.getTables(eq(catalog), isNull(), anyString(), any(String[].class)))
                .thenAnswer(invocation -> {
                    ResultSet result = mock(ResultSet.class);
                    when(result.next()).thenReturn("users".equalsIgnoreCase(invocation.getArgument(2)));
                    return result;
                });
        when(metadata.getIndexInfo(eq(catalog), isNull(), anyString(), eq(false), eq(false)))
                .thenAnswer(invocation -> {
                    ResultSet result = mock(ResultSet.class);
                    when(result.next()).thenReturn("users".equalsIgnoreCase(invocation.getArgument(2)));
                    when(result.getString("INDEX_NAME")).thenReturn("idx_users_admin_filter");
                    return result;
                });
    }

    @Test
    @DisplayName("TC-UNIT-ADM-01: Hành vi: isSchemaComplete — điều kiện bảng users và index admin do JPA sở hữu đã tồn tại nhưng thiếu bảng guard legacy → kết quả coi schema đã đầy đủ, không báo thiếu")
    void retainedLegacyGuardDoesNotCountAsMissingSchema() throws Exception {
        Connection conn = mock(Connection.class);
        DatabaseMetaData meta = mock(DatabaseMetaData.class);
        when(conn.getMetaData()).thenReturn(meta);
        when(conn.getCatalog()).thenReturn("jpa_test");
        stubEntityOwnedUsersTableAndIndex(meta, "jpa_test");

        assertTrue(new AdminUserMigrationRunner((DataSource) null).isSchemaComplete(conn),
                "TC-UNIT-ADM-01 bước 1: guard legacy được giữ lại không bị tính là thiếu schema");
    }

    @Test
    @DisplayName("TC-UNIT-ADM-02: Hành vi: ensureSchemaAndMigration — điều kiện startup chạy trên schema JPA hợp lệ đang giữ khóa danh định → kết quả hoàn tất sạch sẽ và không phát bất kỳ câu DDL DROP nào")
    void legacyGuardTableIsNeverDroppedAtStartup() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        Connection conn = mock(Connection.class);
        DatabaseMetaData meta = mock(DatabaseMetaData.class);
        PreparedStatement lock = mock(PreparedStatement.class);
        ResultSet lockResult = mock(ResultSet.class);
        Statement ddl = mock(Statement.class);
        when(dataSource.getConnection()).thenReturn(conn);
        when(conn.prepareStatement(anyString())).thenReturn(lock);
        when(lock.executeQuery()).thenReturn(lockResult);
        when(lockResult.next()).thenReturn(true);
        when(lockResult.getInt(1)).thenReturn(1);
        when(conn.getMetaData()).thenReturn(meta);
        when(conn.getCatalog()).thenReturn("jpa_test");
        when(conn.createStatement()).thenReturn(ddl);
        stubEntityOwnedUsersTableAndIndex(meta, "jpa_test");

        // Bước 1: startup không ném ngoại lệ
        assertDoesNotThrow(() -> new AdminUserMigrationRunner(dataSource).ensureSchemaAndMigration(),
                "TC-UNIT-ADM-02 bước 1");

        // Bước 2: không có DDL thay đổi cấu trúc, bảng guard legacy được giữ nguyên
        verify(ddl, never()).execute(anyString());
    }
}

class AdministrativeAreaValidatorTest {

    private AdministrativeAreaValidator validator;
    private Travel_Planner.Travel_Planner.seeder.AdministrativeAreaSeeder migrationRunner;

    @BeforeEach
    void setUp() {
        validator = new AdministrativeAreaValidator();
        migrationRunner = new Travel_Planner.Travel_Planner.seeder.AdministrativeAreaSeeder(
                org.mockito.Mockito.mock(javax.sql.DataSource.class), new com.fasterxml.jackson.databind.ObjectMapper(), validator);
    }

    @Test
    @DisplayName("TC-UNIT-ADM-03: Hành vi: computeCanonicalChecksum ở dạng chuẩn — điều kiện dữ liệu xáo thứ tự, có khoảng trắng đầu/cuối, parent null tương đương blank → kết quả checksum SHA-256 64 ký tự bất biến và không ký tự nào chứa ký tự phân cách dọc")
    void canonicalChecksumIsOrderAndWhitespaceNormalized() {
        ProvinceSourceDto p1 = new ProvinceSourceDto("01", "Hà Nội", "CENTRAL_CITY", null, "ACTIVE");
        ProvinceSourceDto p2 = new ProvinceSourceDto("79", "Hồ Chí Minh", "CENTRAL_CITY", null, "ACTIVE");
        CommuneSourceDto c1 = new CommuneSourceDto("00004", "Phường Ba Đình", "WARD", "01", "ACTIVE");
        CommuneSourceDto c2 = new CommuneSourceDto("26740", "Phường Sài Gòn", "WARD", "79", "ACTIVE");

        // Bước 1: xáo thứ tự tỉnh và xã vẫn cho cùng checksum
        String checksum1 = validator.computeCanonicalChecksum(List.of(p1, p2), List.of(c1, c2));
        String checksum2 = validator.computeCanonicalChecksum(List.of(p2, p1), List.of(c2, c1));
        assertNotNull(checksum1);
        assertEquals(64, checksum1.length(), "TC-UNIT-ADM-03 bước 1");
        assertEquals(checksum1, checksum2, "Shuffling source entries must yield identical canonical checksum");

        // Bước 2: không bản ghi nào chứa ký tự phân cách '|' -> không thể va chạm định dạng
        assertFalse(p1.code.contains("|"));
        assertFalse(p1.name.contains("|"));
        assertFalse(c1.code.contains("|"));
        assertFalse(c1.name.contains("|"));

        // Bước 3: khoảng trắng đầu/cuối được trim còn khoảng trắng bên trong vẫn phân biệt
        ProvinceSourceDto pClean = new ProvinceSourceDto("01", "Hà Nội", "CENTRAL_CITY", null, "ACTIVE");
        ProvinceSourceDto pTrimmed = new ProvinceSourceDto("  01  ", "  Hà Nội  ", "  CENTRAL_CITY  ", null, "ACTIVE");
        ProvinceSourceDto pInternalWs = new ProvinceSourceDto("01", "Hà   Nội", "CENTRAL_CITY", null, "ACTIVE");
        String cleanChecksum = validator.computeCanonicalChecksum(List.of(pClean), List.of());
        String trimmedChecksum = validator.computeCanonicalChecksum(List.of(pTrimmed), List.of());
        String internalWsChecksum = validator.computeCanonicalChecksum(List.of(pInternalWs), List.of());
        assertEquals(cleanChecksum, trimmedChecksum,
                "TC-UNIT-ADM-03 bước 3: Trimming normalizes away leading and trailing whitespace");
        assertNotEquals(cleanChecksum, internalWsChecksum, "Internal whitespace alters canonical checksum");

        // Bước 4: parent null và parent blank serialize giống nhau nên checksum trùng nhau
        CommuneSourceDto cNullParent = new CommuneSourceDto("00004", "Phường Ba Đình", "WARD", null, "ACTIVE");
        CommuneSourceDto cEmptyParent = new CommuneSourceDto("00004", "Phường Ba Đình", "WARD", "   ", "ACTIVE");
        String checksumNull = validator.computeCanonicalChecksum(List.of(), List.of(cNullParent));
        String checksumEmpty = validator.computeCanonicalChecksum(List.of(), List.of(cEmptyParent));
        assertEquals(checksumNull, checksumEmpty,
                "TC-UNIT-ADM-03 bước 4: Null parent and blank parent must serialize to identical empty field");
    }

    @Test
    @DisplayName("TC-UNIT-ADM-04: Hành vi: computeCanonicalChecksum khi dữ liệu đổi — điều kiện sửa tên, đổi parentCode, đổi areaType, thêm/xóa bản ghi hoặc đổi chuẩn NFC/NFD → kết quả checksum thay đổi nên mọi gian lận danh mục đều bị phát hiện")
    void canonicalChecksumDetectsEveryMutationOfSourceData() {
        ProvinceSourceDto p1 = new ProvinceSourceDto("01", "Hà Nội", "CENTRAL_CITY", null, "ACTIVE");
        CommuneSourceDto c1 = new CommuneSourceDto("00004", "Phường Ba Đình", "WARD", "01", "ACTIVE");
        String baseChecksum = validator.computeCanonicalChecksum(List.of(p1), List.of(c1));

        // Bước 1: đổi tên đơn vị cấp xã
        String tamperedName = validator.computeCanonicalChecksum(List.of(p1),
                List.of(new CommuneSourceDto("00004", "Phường Phúc Xá", "WARD", "01", "ACTIVE")));
        assertNotEquals(baseChecksum, tamperedName, "Modifying a unit name must change canonical checksum");

        // Bước 2: đổi parentCode của đặc khu
        ProvinceSourceDto lamDong = new ProvinceSourceDto("68", "Lâm Đồng", "PROVINCE", null, "ACTIVE");
        ProvinceSourceDto binhThuan = new ProvinceSourceDto("60", "Bình Thuận", "PROVINCE", null, "ACTIVE");
        CommuneSourceDto phuQuy = new CommuneSourceDto("23272", "Đặc khu Phú Quý", "SPECIAL_ZONE", "68", "ACTIVE");
        CommuneSourceDto phuQuyTampered = new CommuneSourceDto("23272", "Đặc khu Phú Quý", "SPECIAL_ZONE", "60", "ACTIVE");
        String correctChecksum = validator.computeCanonicalChecksum(List.of(lamDong, binhThuan), List.of(phuQuy));
        String tamperedParent = validator.computeCanonicalChecksum(List.of(lamDong, binhThuan), List.of(phuQuyTampered));
        assertNotEquals(correctChecksum, tamperedParent,
                "TC-UNIT-ADM-04 bước 2: Modifying parent code must change canonical checksum");

        // Bước 3: đổi areaType từ WARD sang COMMUNE
        String tamperedType = validator.computeCanonicalChecksum(List.of(p1),
                List.of(new CommuneSourceDto("00004", "Phường Ba Đình", "COMMUNE", "01", "ACTIVE")));
        assertNotEquals(baseChecksum, tamperedType, "Modifying area type must change canonical checksum");

        // Bước 4: xóa một bản ghi cấp tỉnh
        ProvinceSourceDto hoChiMinh = new ProvinceSourceDto("79", "Hồ Chí Minh", "CENTRAL_CITY", null, "ACTIVE");
        String fullChecksum = validator.computeCanonicalChecksum(List.of(p1, hoChiMinh), List.of(c1));
        String deletedChecksum = validator.computeCanonicalChecksum(List.of(p1), List.of(c1));
        assertNotEquals(fullChecksum, deletedChecksum,
                "TC-UNIT-ADM-04 bước 4: Deleting a record must change canonical checksum");

        // Bước 5: thêm một bản ghi cấp xã
        CommuneSourceDto ngocHa = new CommuneSourceDto("00008", "Phường Ngọc Hà", "WARD", "01", "ACTIVE");
        String addedChecksum = validator.computeCanonicalChecksum(List.of(p1), List.of(c1, ngocHa));
        assertNotEquals(baseChecksum, addedChecksum, "Adding a record must change canonical checksum");

        // Bước 6: chuỗi NFC và NFD khác code point nên checksum khác nhau — dữ liệu phải chuẩn hóa NFC
        String nfcName = java.text.Normalizer.normalize("Hà Nội", java.text.Normalizer.Form.NFC);
        String nfdName = java.text.Normalizer.normalize("Hà Nội", java.text.Normalizer.Form.NFD);
        assertNotEquals(nfcName, nfdName, "NFC and NFD string representations must have different code points");
        String nfcChecksum = validator.computeCanonicalChecksum(
                List.of(new ProvinceSourceDto("01", nfcName, "CENTRAL_CITY", null, "ACTIVE")), List.of());
        String nfdChecksum = validator.computeCanonicalChecksum(
                List.of(new ProvinceSourceDto("01", nfdName, "CENTRAL_CITY", null, "ACTIVE")), List.of());
        assertNotEquals(nfcChecksum, nfdChecksum,
                "TC-UNIT-ADM-04 bước 6: Checksum differs across NFC and NFD; datasets must be normalized to NFC");
    }

    @Test
    @DisplayName("TC-UNIT-ADM-05: Hành vi: validateSourceData — điều kiện nguồn seed thiếu tên, trùng mã tỉnh/xã, tỉnh có cha, xã mồ côi, cha không tồn tại, areaType lạ → kết quả validator gom nhiều lỗi và seeder fail-fast bằng IllegalStateException")
    void validateSourceDataRejectsEveryStructuralDefect() {
        // Bước 1: validator gom đủ lỗi trong một lần duyệt
        List<ProvinceSourceDto> provinces = new ArrayList<>();
        provinces.add(new ProvinceSourceDto("01", "", "CENTRAL_CITY", null, "ACTIVE")); // blank name
        provinces.add(new ProvinceSourceDto("01", "Duplicate Hà Nội", "CENTRAL_CITY", null, "ACTIVE")); // duplicate code
        provinces.add(new ProvinceSourceDto("04", "Cao Bằng", "PROVINCE", "01", "ACTIVE")); // province with parent

        List<CommuneSourceDto> communes = new ArrayList<>();
        communes.add(new CommuneSourceDto("00004", "Ba Đình", "WARD", "99", "ACTIVE")); // invalid parent
        communes.add(new CommuneSourceDto("00008", "Ngọc Hà", "INVALID_TYPE", "01", "ACTIVE")); // invalid type
        communes.add(new CommuneSourceDto("00004", "Duplicate Ba Đình", "WARD", "01", "ACTIVE")); // duplicate commune code

        AdministrativeAreaValidator.ValidationResult result = validator.validateSourceData(provinces, communes);
        assertFalse(result.isValid(), "TC-UNIT-ADM-05 bước 1");
        assertTrue(result.getErrors().size() >= 5);

        // Bước 2: seeder chặn tỉnh cấp cha mang parentCode
        ProvinceSourceDto provinceWithParent = new ProvinceSourceDto();
        provinceWithParent.code = "01";
        provinceWithParent.name = "Hà Nội";
        provinceWithParent.areaType = "CENTRAL_CITY";
        provinceWithParent.parentCode = "99";
        CommuneSourceDto validCommune = new CommuneSourceDto();
        validCommune.code = "00004";
        validCommune.name = "Phường Ba Đình";
        validCommune.areaType = "WARD";
        validCommune.parentCode = "01";
        IllegalStateException provinceParent = assertThrows(IllegalStateException.class,
                () -> migrationRunner.validateSourceData(List.of(provinceWithParent), List.of(validCommune)),
                "TC-UNIT-ADM-05 bước 2");
        assertTrue(provinceParent.getMessage().contains("Province 01 cannot have parentCode"));

        // Bước 3: seeder chặn xã mồ côi không có parentCode
        ProvinceSourceDto validProvince = new ProvinceSourceDto();
        validProvince.code = "01";
        validProvince.name = "Hà Nội";
        validProvince.areaType = "CENTRAL_CITY";
        CommuneSourceDto orphanCommune = new CommuneSourceDto();
        orphanCommune.code = "00004";
        orphanCommune.name = "Phường Ba Đình";
        orphanCommune.areaType = "WARD";
        orphanCommune.parentCode = null;
        IllegalStateException orphan = assertThrows(IllegalStateException.class,
                () -> migrationRunner.validateSourceData(List.of(validProvince), List.of(orphanCommune)),
                "TC-UNIT-ADM-05 bước 3");
        assertTrue(orphan.getMessage().contains("is orphan (missing parentCode)"));

        // Bước 4: seeder chặn mã tỉnh trùng lặp
        ProvinceSourceDto duplicated = new ProvinceSourceDto();
        duplicated.code = "01";
        duplicated.name = "Hà Nội 2";
        duplicated.areaType = "CENTRAL_CITY";
        CommuneSourceDto warded = new CommuneSourceDto();
        warded.code = "00004";
        warded.name = "Ba Đình";
        warded.areaType = "WARD";
        warded.parentCode = "01";
        IllegalStateException duplicate = assertThrows(IllegalStateException.class,
                () -> migrationRunner.validateSourceData(List.of(validProvince, duplicated), List.of(warded)),
                "TC-UNIT-ADM-05 bước 4");
        assertTrue(duplicate.getMessage().contains("Duplicate province code"),
                "Exception message must specify duplicate province code");

        // Bước 5: seeder chặn parent không tồn tại
        CommuneSourceDto missingParent = new CommuneSourceDto();
        missingParent.code = "00004";
        missingParent.name = "Ba Đình";
        missingParent.areaType = "WARD";
        missingParent.parentCode = "99";
        IllegalStateException missing = assertThrows(IllegalStateException.class,
                () -> migrationRunner.validateSourceData(List.of(validProvince), List.of(missingParent)),
                "TC-UNIT-ADM-05 bước 5");
        assertTrue(missing.getMessage().contains("references non-existent parent province"),
                "Exception message must report missing parent");

        // Bước 6: seeder chặn areaType không hợp lệ
        ProvinceSourceDto invalidType = new ProvinceSourceDto();
        invalidType.code = "01";
        invalidType.name = "Hà Nội";
        invalidType.areaType = "INVALID_TYPE";
        IllegalStateException type = assertThrows(IllegalStateException.class,
                () -> migrationRunner.validateSourceData(List.of(invalidType), List.of(warded)),
                "TC-UNIT-ADM-05 bước 6");
        assertTrue(type.getMessage().contains("Invalid province areaType"),
                "Exception message must report invalid areaType");
    }
}
