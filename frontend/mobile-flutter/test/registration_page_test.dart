import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:file_picker/file_picker.dart';

import 'dart:typed_data';

import 'package:mobile/registration_page.dart';

void main() {
  for (final actor in RegistrationActor.values) {
    testWidgets('registers ${actor.apiValue} with the correct fields', (
      tester,
    ) async {
      tester.view.physicalSize = const Size(800, 1200);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      Map<String, dynamic>? submitted;
      await tester.pumpWidget(
        MaterialApp(
          home: RegistrationPage(
            actor: actor,
            endpoint: 'http://localhost/api/registrations',
            pickDocument: actor == RegistrationActor.carrier
                ? () async => PlatformFile(
                    name: 'permis.pdf',
                    size: 3,
                    bytes: Uint8List.fromList([1, 2, 3]),
                  )
                : null,
            submit: (payload, document) async {
              submitted = payload;
              return actor == RegistrationActor.carrier ? 202 : 201;
            },
          ),
        ),
      );
      final fields = find.byType(TextFormField);
      expect(fields, findsNWidgets(actor == RegistrationActor.carrier ? 7 : 5));
      final values = [
        'Salma',
        'Test',
        'salma@example.com',
        'TestPassword123',
        'TestPassword123',
        if (actor == RegistrationActor.carrier) ...['12345-A-6', '1200'],
      ];
      for (var i = 0; i < values.length; i++) {
        await tester.ensureVisible(fields.at(i));
        await tester.enterText(fields.at(i), values[i]);
      }
      if (actor == RegistrationActor.carrier) {
        final documentButton = find.ancestor(
          of: find.text('Joindre permis / justificatif'),
          matching: find.byType(OutlinedButton),
        );
        await tester.scrollUntilVisible(
          documentButton,
          200,
          scrollable: find.byType(Scrollable).first,
        );
        await tester.tap(documentButton);
        await tester.pumpAndSettle();
      }
      final button = find.text('Créer mon compte');
      await tester.ensureVisible(button);
      await tester.tap(button);
      await tester.pumpAndSettle();
      expect(submitted?['type'], actor.apiValue);
      expect(submitted?['email'], 'salma@example.com');
      expect(
        submitted?.containsKey('immatriculation'),
        actor == RegistrationActor.carrier,
      );
      if (actor == RegistrationActor.carrier) {
        expect(submitted?['capaciteKg'], 1200);
      }
      expect(
        find.text(
          actor == RegistrationActor.carrier
              ? 'En attente de validation administrateur'
              : 'Votre compte est créé.',
        ),
        findsOneWidget,
      );
    });
  }

  testWidgets('rejects mismatched passwords and displays server errors', (
    tester,
  ) async {
    var calls = 0;
    await tester.pumpWidget(
      MaterialApp(
        home: RegistrationPage(
          actor: RegistrationActor.client,
          endpoint: 'http://localhost/api/registrations',
          submit: (_, _) async {
            calls++;
            throw const RegistrationFailure(409);
          },
        ),
      ),
    );
    final fields = find.byType(TextFormField);
    final values = [
      'Salma',
      'Test',
      'salma@example.com',
      'TestPassword123',
      'Different123',
    ];
    for (var i = 0; i < values.length; i++) {
      await tester.ensureVisible(fields.at(i));
      await tester.enterText(fields.at(i), values[i]);
    }
    final button = find.text('Créer mon compte');
    await tester.ensureVisible(button);
    await tester.tap(button);
    await tester.pumpAndSettle();
    expect(calls, 0);
    await tester.ensureVisible(fields.at(4));
    await tester.enterText(fields.at(4), 'TestPassword123');
    await tester.ensureVisible(button);
    await tester.tap(button);
    await tester.pumpAndSettle();
    expect(calls, 1);
    expect(
      find.text('Cette adresse ou immatriculation est déjà utilisée.'),
      findsOneWidget,
    );
  });
}
