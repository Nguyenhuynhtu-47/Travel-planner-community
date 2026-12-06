package Travel_Planner.Travel_Planner.service.impl;

import Travel_Planner.Travel_Planner.dto.request.CreateAdministrativeAreaRequest;
import Travel_Planner.Travel_Planner.dto.request.UpdateAdministrativeAreaRequest;
import Travel_Planner.Travel_Planner.dto.response.AdministrativeAreaResponse;
import Travel_Planner.Travel_Planner.dto.response.AdministrativeAreaSearchResultResponse;
import Travel_Planner.Travel_Planner.exception.BadRequestException;
import Travel_Planner.Travel_Planner.exception.ConflictException;
import Travel_Planner.Travel_Planner.exception.ResourceNotFoundException;
import Travel_Planner.Travel_Planner.model.AdministrativeArea;
import Travel_Planner.Travel_Planner.model.enums.AdministrativeAreaStatus;
import Travel_Planner.Travel_Planner.model.enums.AdministrativeAreaType;
import Travel_Planner.Travel_Planner.model.enums.AdministrativeAreaTrustClassification;
import Travel_Planner.Travel_Planner.repository.AdministrativeAreaRepository;
import Travel_Planner.Travel_Planner.repository.PlaceRepository;
import Travel_Planner.Travel_Planner.service.AdministrativeAreaService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class AdministrativeAreaServiceImpl implements AdministrativeAreaService {

    private static final Logger log = LoggerFactory.getLogger(AdministrativeAreaServiceImpl.class);

    private final AdministrativeAreaRepository administrativeAreaRepository;
    private final PlaceRepository placeRepository;

    public AdministrativeAreaServiceImpl(AdministrativeAreaRepository administrativeAreaRepository,
                                         PlaceRepository placeRepository) {
        this.administrativeAreaRepository = administrativeAreaRepository;
        this.placeRepository = placeRepository;
    }

    @Override
    public List<AdministrativeAreaResponse> getProvinces() {
        List<AdministrativeArea> entities = administrativeAreaRepository.findByAreaTypeInAndStatusOrderByCodeAsc(
                List.of(AdministrativeAreaType.PROVINCE, AdministrativeAreaType.CENTRAL_CITY),
                AdministrativeAreaStatus.ACTIVE
        );
        var childCounts = administrativeAreaRepository.countChildrenByParentCode(
                AdministrativeAreaStatus.ACTIVE,
                AdministrativeAreaTrustClassification.UNVERIFIED_AND_QUARANTINED
        ).stream().collect(Collectors.toMap(
                row -> row[0].toString(),
                row -> ((Number) row[1]).longValue()
        ));
        return entities.stream().map(entity -> {
            AdministrativeAreaResponse response = AdministrativeAreaResponse.fromEntity(entity);
            response.setChildrenCount(childCounts.getOrDefault(entity.getCode(), 0L));
            return response;
        }).collect(Collectors.toList());
    }

    @Override
    public List<AdministrativeAreaResponse> getChildren(String parentCode) {
        if (parentCode == null || parentCode.isBlank()) {
            throw new BadRequestException("Mã đơn vị hành chính cha không được để trống");
        }
        String cleanParentCode = parentCode.trim();

        // Verify parent exists
        if (!administrativeAreaRepository.existsByCode(cleanParentCode)) {
            throw new ResourceNotFoundException("Không tìm thấy đơn vị hành chính với mã: " + cleanParentCode);
        }

        List<AdministrativeArea> entities = administrativeAreaRepository.findNonQuarantinedChildrenByParentCode(
                cleanParentCode,
                AdministrativeAreaStatus.ACTIVE
        );
        return entities.stream()
                .map(AdministrativeAreaResponse::fromEntity)
                .collect(Collectors.toList());
    }

    @Override
    public List<AdministrativeAreaSearchResultResponse> searchAreas(String query, int limit) {
        if (query == null || query.isBlank()) {
            return Collections.emptyList();
        }

        String trimmed = query.trim();
        if (trimmed.length() > 100) {
            throw new BadRequestException("Từ khóa tìm kiếm không được vượt quá 100 ký tự");
        }

        int effectiveLimit = Math.max(1, Math.min(50, limit));
        String normalized = LocationRankingServiceImpl.normalizeText(trimmed);
        if (normalized.isBlank()) {
            return Collections.emptyList();
        }

        List<AdministrativeArea> entities = administrativeAreaRepository.searchNonQuarantined(
                normalized,
                trimmed,
                normalized,
                normalized + "%",
                AdministrativeAreaStatus.ACTIVE,
                PageRequest.of(0, effectiveLimit)
        );

        return entities.stream()
                .map(AdministrativeAreaSearchResultResponse::fromEntity)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public AdministrativeAreaResponse create(CreateAdministrativeAreaRequest request) {
        String code = request.code().trim();
        String name = request.name().trim();
        AdministrativeAreaType type = request.areaType();
        if (administrativeAreaRepository.existsByCode(code)) {
            throw new ConflictException("Mã đơn vị hành chính đã tồn tại: " + code);
        }

        AdministrativeArea parent = null;
        String requestedParentCode = request.parentCode() == null ? null : request.parentCode().trim();
        if (type == null) {
            throw new BadRequestException("Loại đơn vị hành chính là bắt buộc");
        }
        if (type.isProvinceLevel()) {
            if (requestedParentCode != null && !requestedParentCode.isBlank()) {
                throw new BadRequestException("Đơn vị cấp tỉnh không được có đơn vị cha");
            }
        } else if (type.isCommuneLevel()) {
            if (requestedParentCode == null || requestedParentCode.isBlank()) {
                throw new BadRequestException("Đơn vị cấp xã phải thuộc một tỉnh/thành phố");
            }
            parent = administrativeAreaRepository.findByCode(requestedParentCode)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Không tìm thấy tỉnh/thành phố cha với mã: " + requestedParentCode));
            if (!parent.getAreaType().isProvinceLevel() || parent.getStatus() != AdministrativeAreaStatus.ACTIVE) {
                throw new BadRequestException("Đơn vị cha phải là tỉnh/thành phố đang hoạt động");
            }
        } else {
            throw new BadRequestException("Loại đơn vị hành chính không hợp lệ");
        }

        AdministrativeArea area = AdministrativeArea.builder()
                .code(code)
                .name(name)
                .normalizedName(LocationRankingServiceImpl.normalizeText(name))
                .areaType(type)
                .parent(parent)
                .status(AdministrativeAreaStatus.ACTIVE)
                .trustClassification(AdministrativeAreaTrustClassification.VERIFIED_WITH_LIMITATIONS)
                .source("ADMIN_MANAGED")
                .build();
        AdministrativeArea saved;
        try {
            saved = administrativeAreaRepository.saveAndFlush(area);
        } catch (org.springframework.dao.DataIntegrityViolationException ex) {
            throw new ConflictException("Không thể tạo đơn vị: mã đã tồn tại hoặc dữ liệu vi phạm ràng buộc.");
        }
        clearCache();
        return AdministrativeAreaResponse.fromEntity(saved);
    }

    @Override
    @Transactional
    public AdministrativeAreaResponse update(String code, UpdateAdministrativeAreaRequest request) {
        String cleanCode = requireCode(code);
        String name = request.name().trim();
        AdministrativeArea area = administrativeAreaRepository.findByCode(cleanCode)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy đơn vị hành chính với mã: " + cleanCode));
        area.setName(name);
        area.setNormalizedName(LocationRankingServiceImpl.normalizeText(name));
        AdministrativeArea saved = administrativeAreaRepository.saveAndFlush(area);
        clearCache();
        return AdministrativeAreaResponse.fromEntity(saved);
    }

    @Override
    @Transactional
    public void delete(String code) {
        String cleanCode = requireCode(code);
        AdministrativeArea area = administrativeAreaRepository.findByCode(cleanCode)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy đơn vị hành chính với mã: " + cleanCode));
        if (area.getAreaType().isProvinceLevel() && administrativeAreaRepository.existsByParent_AreaId(area.getAreaId())) {
            throw new ConflictException("Không thể ngừng hoạt động tỉnh/thành phố vì vẫn còn đơn vị cấp dưới.");
        }
        if (placeRepository.existsByAdministrativeArea_AreaId(area.getAreaId())) {
            throw new ConflictException("Không thể ngừng hoạt động đơn vị vì vẫn có địa điểm đang liên kết.");
        }
        area.setStatus(AdministrativeAreaStatus.INACTIVE);
        administrativeAreaRepository.saveAndFlush(area);
        clearCache();
    }

    private String requireCode(String code) {
        if (code == null || code.isBlank()) {
            throw new BadRequestException("Mã đơn vị hành chính không được để trống");
        }
        return code.trim();
    }

    @Override
    public AdministrativeAreaResponse getByCode(String code) {
        if (code == null || code.isBlank()) {
            throw new BadRequestException("Mã đơn vị hành chính không được để trống");
        }
        String cleanCode = code.trim();

        AdministrativeArea entity = administrativeAreaRepository.findByCode(cleanCode)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn vị hành chính với mã: " + cleanCode));
        return AdministrativeAreaResponse.fromEntity(entity);
    }

    @Override
    public void clearCache() {
        // No process-local read cache: all Backend instances observe MySQL immediately.
        log.debug("Administrative area reads use MySQL directly; no local cache to invalidate");
    }
}
