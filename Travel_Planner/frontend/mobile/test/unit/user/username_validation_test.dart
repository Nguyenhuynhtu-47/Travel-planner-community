import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/features/auth/presentation/screens/register_screen.dart';

void main() {
  group('Mobile Username Validation Tests', () {
    test(
      'TC-FE-UNIT-USER-01: Kiểm tra username khi đăng ký — Để trống, chứa khoảng trắng, sai độ dài hoặc ký tự đặc biệt thì trả thông báo lỗi tương ứng',
      () {
        // Bước 1: Null, chuỗi rỗng và chỉ có khoảng trắng đều bắt buộc nhập.
        expect(
          RegisterScreen.validateUsername(null),
          equals('Vui lòng nhập tên đăng nhập'),
        );
        expect(
          RegisterScreen.validateUsername(''),
          equals('Vui lòng nhập tên đăng nhập'),
        );
        expect(
          RegisterScreen.validateUsername('   '),
          equals('Vui lòng nhập tên đăng nhập'),
        );

        // Bước 2: Khoảng trắng dau, cuoi hoặc giữa ten bi tu choi.
        expect(
          RegisterScreen.validateUsername('user name'),
          equals('Tên đăng nhập không được chứa khoảng trắng'),
        );
        expect(
          RegisterScreen.validateUsername(' user'),
          equals('Tên đăng nhập không được chứa khoảng trắng'),
        );
        expect(
          RegisterScreen.validateUsername('user '),
          equals('Tên đăng nhập không được chứa khoảng trắng'),
        );
        expect(
          RegisterScreen.validateUsername('user  travel'),
          equals('Tên đăng nhập không được chứa khoảng trắng'),
        );

        // Bước 3: Ngắn hơn 3 hoặc dài hơn 50 ký tự vi phạm rang buoc do dai.
        expect(
          RegisterScreen.validateUsername('a'),
          equals('Tên đăng nhập phải từ 3 đến 50 ký tự'),
        );
        expect(
          RegisterScreen.validateUsername('ab'),
          equals('Tên đăng nhập phải từ 3 đến 50 ký tự'),
        );
        expect(
          RegisterScreen.validateUsername('a' * 51),
          equals('Tên đăng nhập phải từ 3 đến 50 ký tự'),
        );

        // Bước 4: Ky tu dac biet va chu co dau ngoai bo dinh dang chinh sach.
        expect(
          RegisterScreen.validateUsername('user@travel'),
          equals(
            'Tên đăng nhập chỉ được chứa chữ cái, số, dấu gạch dưới và dấu chấm',
          ),
        );
        expect(
          RegisterScreen.validateUsername('user#123'),
          equals(
            'Tên đăng nhập chỉ được chứa chữ cái, số, dấu gạch dưới và dấu chấm',
          ),
        );
        expect(
          RegisterScreen.validateUsername('user!'),
          equals(
            'Tên đăng nhập chỉ được chứa chữ cái, số, dấu gạch dưới và dấu chấm',
          ),
        );
        expect(
          RegisterScreen.validateUsername('user\$money'),
          equals(
            'Tên đăng nhập chỉ được chứa chữ cái, số, dấu gạch dưới và dấu chấm',
          ),
        );
        expect(
          RegisterScreen.validateUsername('nguyễn_văn_a'),
          equals(
            'Tên đăng nhập chỉ được chứa chữ cái, số, dấu gạch dưới và dấu chấm',
          ),
        );
      },
    );

    test(
      'TC-FE-UNIT-USER-02: Chấp nhận username hợp lệ — Chuỗi khớp pattern RegisterRequest của backend thì trả về null',
      () {
        expect(RegisterScreen.validateUsername('hoanganh'), isNull);
        expect(RegisterScreen.validateUsername('user_123'), isNull);
        expect(RegisterScreen.validateUsername('travel.planner'), isNull);
        expect(RegisterScreen.validateUsername('Admin_01.pro'), isNull);
        expect(RegisterScreen.validateUsername('abc'), isNull);
        expect(RegisterScreen.validateUsername('a' * 50), isNull);
      },
    );
  });
}
