import 'dart:ui';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:travel_planner_web/shared/widgets/hover_movement.dart';

void main() {
  group('HoverMovement Widget & Subtle Motion Tests', () {
    testWidgets('TC-UI-APP-26: HoverMovement nhún theo con trỏ — rê chuột vào rồi rời khỏi variant button/slide/card → AnimatedContainer translate đúng dx,dy của từng biến thể rồi trở về 0', (tester) async {
      // bước 1: HoverMovement.button nâng -1.5px theo trục tung
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: Center(
              child: HoverMovement.button(
                child: const SizedBox(
                  key: ValueKey('test-button'),
                  width: 100,
                  height: 40,
                ),
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      // Find the AnimatedContainer
      final animContainerFinder = find.byType(AnimatedContainer);
      expect(animContainerFinder, findsOneWidget);

      AnimatedContainer container = tester.widget(animContainerFinder);
      // Initially, transform has translation (0, 0, 0)
      Matrix4 transform = container.transform ?? Matrix4.identity();
      expect(transform.getTranslation().y, equals(0.0));
      expect(transform.getTranslation().x, equals(0.0));

      // Simulate mouse hover enter
      final buttonGesture =
          await tester.createGesture(kind: PointerDeviceKind.mouse);
      await buttonGesture.addPointer(location: Offset.zero);
      await buttonGesture.moveTo(
        tester.getCenter(find.byKey(const ValueKey('test-button'))),
      );
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 150));

      container = tester.widget(animContainerFinder);
      transform = container.transform ?? Matrix4.identity();
      expect(transform.getTranslation().y, equals(-1.5));
      expect(transform.getTranslation().x, equals(0.0));

      // Simulate mouse exit
      await buttonGesture.moveTo(const Offset(500, 500));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 150));

      container = tester.widget(animContainerFinder);
      transform = container.transform ?? Matrix4.identity();
      expect(transform.getTranslation().y, equals(0.0));
      expect(transform.getTranslation().x, equals(0.0));

      await buttonGesture.removePointer();

      // bước 2: HoverMovement.slide trượt +2.0px theo trục hoành
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: Center(
              child: HoverMovement.slide(
                child: const SizedBox(
                  key: ValueKey('test-slide'),
                  width: 200,
                  height: 40,
                ),
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(animContainerFinder, findsOneWidget);

      final slideGesture = await tester.createGesture(
        kind: PointerDeviceKind.mouse,
      );
      await slideGesture.addPointer(location: Offset.zero);
      await slideGesture.moveTo(
        tester.getCenter(find.byKey(const ValueKey('test-slide'))),
      );
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 150));

      container = tester.widget(animContainerFinder);
      transform = container.transform ?? Matrix4.identity();
      expect(transform.getTranslation().x, equals(2.0));
      expect(transform.getTranslation().y, equals(0.0));

      // Exit
      await slideGesture.moveTo(const Offset(500, 500));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 150));

      container = tester.widget(animContainerFinder);
      transform = container.transform ?? Matrix4.identity();
      expect(transform.getTranslation().x, equals(0.0));
      expect(transform.getTranslation().y, equals(0.0));

      await slideGesture.removePointer();

      // bước 3: HoverMovement.card nâng -2.0px khi rê vào
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: Center(
              child: HoverMovement.card(
                child: const SizedBox(
                  key: ValueKey('test-card'),
                  width: 200,
                  height: 100,
                ),
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      final cardGesture = await tester.createGesture(
        kind: PointerDeviceKind.mouse,
      );
      await cardGesture.addPointer(location: Offset.zero);
      await cardGesture.moveTo(
        tester.getCenter(find.byKey(const ValueKey('test-card'))),
      );
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 150));

      container = tester.widget(find.byType(AnimatedContainer));
      transform = container.transform ?? Matrix4.identity();
      expect(transform.getTranslation().y, equals(-2.0));
      expect(transform.getTranslation().x, equals(0.0));

      await cardGesture.removePointer();
    });
  });
}
