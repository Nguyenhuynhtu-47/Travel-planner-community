import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/core/utils/place_category_helper.dart';
import 'package:mobile/features/itinerary/data/models/destination_summary.dart';
import 'package:mobile/features/itinerary/data/models/itinerary_place.dart';
import 'package:mobile/features/itinerary/data/models/place_summary.dart';

void main() {
  group('PlaceCategoryHelper', () {
    test(
      'TC-FE-UNIT-PL-11: Địa phương hóa nhóm địa điểm — Enum chuẩn lẫn synonym ra tiếng Việt, viết hoa/thường có khoảng trắng vẫn khớp, giá trị lạ và rỗng có fallback an toàn',
      () {
        // Bước 1: Cac enum chuan cua PlaceCategory duoc dich chinh xac.
        expect(PlaceCategoryHelper.localize('ATTRACTION'), 'Điểm tham quan');
        expect(PlaceCategoryHelper.localize('RESTAURANT'), 'Nhà hàng');
        expect(PlaceCategoryHelper.localize('HOTEL'), 'Khách sạn');
        expect(PlaceCategoryHelper.localize('CAFE'), 'Quán cà phê');
        expect(PlaceCategoryHelper.localize('ENTERTAINMENT'), 'Giải trí');
        expect(PlaceCategoryHelper.localize('SHOPPING'), 'Cửa hàng');
        expect(PlaceCategoryHelper.localize('OTHER'), 'Khác');

        // Bước 2: Hoa thuong va khoang trang dua dau duoc chuan hoa truoc khi tra tu dien.
        expect(PlaceCategoryHelper.localize('  attraction  '), 'Điểm tham quan');
        expect(PlaceCategoryHelper.localize('Restaurant'), 'Nhà hàng');
        expect(PlaceCategoryHelper.localize('cafe'), 'Quán cà phê');
        expect(PlaceCategoryHelper.localize('HOTEL '), 'Khách sạn');

        // Bước 3: Synonym va sub-category cua provider ngoai ra ket qua tieng Viet tu nhien.
        expect(PlaceCategoryHelper.localize('SHOP'), 'Cửa hàng');
        expect(PlaceCategoryHelper.localize('STORE'), 'Cửa hàng');
        expect(PlaceCategoryHelper.localize('LODGING'), 'Khách sạn');
        expect(PlaceCategoryHelper.localize('COFFEE'), 'Quán cà phê');
        expect(PlaceCategoryHelper.localize('BAR'), 'Quán bar / Pub');
        expect(PlaceCategoryHelper.localize('PUB'), 'Quán bar / Pub');
        expect(PlaceCategoryHelper.localize('MUSEUM'), 'Bảo tàng');
        expect(PlaceCategoryHelper.localize('PARK'), 'Công viên');
        expect(PlaceCategoryHelper.localize('BEACH'), 'Bãi biển');
        expect(PlaceCategoryHelper.localize('NATURE'), 'Thiên nhiên');
        expect(
          PlaceCategoryHelper.localize('TOURIST_ATTRACTION'),
          'Điểm tham quan',
        );
        expect(PlaceCategoryHelper.localize('RESORT'), 'Khu nghỉ dưỡng');
        expect(PlaceCategoryHelper.localize('HOMESTAY'), 'Homestay');
        expect(PlaceCategoryHelper.localize('TEMPLE'), 'Chùa / Đền');

        // Bước 4: Null, rong, chi co khoang trang tra ve fallback va nhan fallback tuy chon.
        expect(PlaceCategoryHelper.localize(null), 'Khác');
        expect(PlaceCategoryHelper.localize(''), 'Khác');
        expect(PlaceCategoryHelper.localize('   '), 'Khác');
        expect(
          PlaceCategoryHelper.localize(null, fallback: 'Chưa xác định'),
          'Chưa xác định',
        );

        // Bước 5: Chuoi da Viet hoa san giu nguyen, key la format hoa dau cau an toan.
        expect(
          PlaceCategoryHelper.localize('Điểm tham quan'),
          'Điểm tham quan',
        );
        expect(PlaceCategoryHelper.localize('Khách sạn'), 'Khách sạn');
        expect(
          PlaceCategoryHelper.localize('Quán cà phê ven sông'),
          'Quán cà phê ven sông',
        );
        expect(
          PlaceCategoryHelper.localize('HISTORICAL_MONUMENT'),
          'Historical Monument',
        );
        expect(
          PlaceCategoryHelper.localize('scenic-lookout'),
          'Scenic Lookout',
        );
      },
    );

    test(
      'TC-FE-UNIT-PL-12: Getter localizedCategory — PlaceSummary, DestinationSummary và ItineraryPlace đều dịch category qua helper',
      () {
        const placeSummary = PlaceSummary(
          placeId: 101,
          name: 'Hồ Xuân Hương',
          category: 'ATTRACTION',
          address: 'Đà Lạt',
        );
        expect(placeSummary.localizedCategory, 'Điểm tham quan');

        const destSummary = DestinationSummary(
          destinationId: 202,
          name: 'Khách sạn Colline',
          category: 'HOTEL',
        );
        expect(destSummary.localizedCategory, 'Khách sạn');

        const itineraryPlace = ItineraryPlace(
          id: 303,
          itineraryId: 404,
          place: placeSummary,
        );
        expect(itineraryPlace.localizedCategory, 'Điểm tham quan');
      },
    );
  });
}
