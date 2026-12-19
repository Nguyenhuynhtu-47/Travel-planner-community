import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:mobile/core/network/api_client.dart';
import 'package:mobile/features/auth/presentation/auth_notifier.dart';
import 'package:mobile/features/explore/data/explore_repository.dart';
import 'package:mobile/features/explore/presentation/explore_notifier.dart';
import 'package:mobile/features/explore/presentation/screens/explore_screen.dart';
import 'package:mobile/features/explore/presentation/widgets/itinerary_category_card.dart';

void main() {
  testWidgets('TC-UI-ITN-53: Explore cards render icons from Backend category iconCode', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(1440, 1000);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    var foodIconCode = 'restaurant';
    final client = MockClient((request) async {
      if (request.url.path == '/api/itinerary-categories') {
        return http.Response(
          jsonEncode([
            {'categoryId': 1, 'name': 'Ẩm thực', 'iconCode': foodIconCode},
            {'categoryId': 2, 'name': 'Thiên nhiên', 'iconCode': 'mountain'},
          ]),
          200,
          headers: {'content-type': 'application/json'},
        );
      }
      return http.Response(
        jsonEncode({
          'content': [
            {
              'itineraryId': 99,
              'title': 'Sample trip',
              'location': 'Ha Noi',
              'totalDays': 2,
              'budget': 100,
              'categoryId': 1,
              'categoryName': 'Ẩm thực',
              'viewCount': 1,
              'favoriteCount': 0,
              'ratingCount': 0,
              'averageRating': 0,
            },
          ],
          'pageNumber': 0,
          'pageSize': 6,
          'totalElements': 1,
          'totalPages': 1,
          'last': true,
        }),
        200,
        headers: {'content-type': 'application/json'},
      );
    });
    final notifier = ExploreNotifier(
      repository: ExploreRepository(apiClient: ApiClient(client: client)),
    );

    await tester.pumpWidget(
      MaterialApp(
        home: ExploreScreen(
          authNotifier: AuthNotifier(),
          exploreNotifier: notifier,
        ),
      ),
    );
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 250));

    final foodLabel = find.text('Ẩm thực').first;
    await tester.ensureVisible(foodLabel);
    await tester.pump();
    final foodCard = find.ancestor(
      of: foodLabel,
      matching: find.byType(ItineraryCategoryCard),
    );
    final natureLabel = find.text('Thiên nhiên').first;
    final natureCard = find.ancestor(
      of: natureLabel,
      matching: find.byType(ItineraryCategoryCard),
    );
    expect(
      find.descendant(
        of: foodCard,
        matching: find.byIcon(Icons.restaurant_outlined),
      ),
      findsOneWidget,
    );
    expect(
      find.descendant(
        of: natureCard,
        matching: find.byIcon(Icons.landscape_outlined),
      ),
      findsOneWidget,
    );

    foodIconCode = 'ticket';
    await notifier.refreshAll();
    await tester.pump();
    expect(notifier.categories.first.iconCode, 'ticket');
    expect(
      find.descendant(
        of: find.ancestor(
          of: find.text('Ẩm thực').first,
          matching: find.byType(ItineraryCategoryCard),
        ),
        matching: find.byIcon(Icons.confirmation_number_outlined),
      ),
      findsOneWidget,
    );
  });
}
