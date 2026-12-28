import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/main.dart';
import 'package:mobile/mobile_ui.dart';

void main() {
  testWidgets('portal login displays the brand and connection action', (
    tester,
  ) async {
    await tester.pumpWidget(const LogiTrackApp());
    expect(find.text('LogiTrack'), findsOneWidget);
    expect(find.text('APERÇU DU TRAJET'), findsOneWidget);
    await tester.ensureVisible(find.text('Se connecter'));
    expect(find.text('Se connecter'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('portal feature opens its destination', (tester) async {
    var opened = false;
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: PortalFeature(
            icon: Icons.route_outlined,
            title: 'Mission de transport',
            description: 'Envoyer votre position.',
            onTap: () => opened = true,
          ),
        ),
      ),
    );
    await tester.tap(find.text('Mission de transport'));
    expect(opened, isTrue);
  });
}
