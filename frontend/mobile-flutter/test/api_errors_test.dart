import 'package:flutter_test/flutter_test.dart';
import 'package:mobile/api_errors.dart';

void main() {
  test('explains access denied and missing missions', () {
    expect(const ApiFailure(403).message, contains('droits'));
    expect(const ApiFailure(404).message, contains('introuvable'));
  });

  test('explains conflicts and unavailable dependencies', () {
    expect(const ApiFailure(409).message, contains('état'));
    expect(const ApiFailure(503).message, contains('indisponible'));
    expect(const ApiFailure(500).message, contains('500'));
  });
}
