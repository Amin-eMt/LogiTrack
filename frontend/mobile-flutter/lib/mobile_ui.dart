import 'package:flutter/material.dart';

const navy = Color(0xff0c2635);
const teal = Color(0xff006b61);
const mint = Color(0xff58d9c1);
const ink = Color(0xff122d41);
const muted = Color(0xff526b79);
const border = Color(0xffdce5e9);

class BrandMark extends StatelessWidget {
  const BrandMark({super.key});

  @override
  Widget build(BuildContext context) => Container(
    width: 46,
    height: 46,
    alignment: Alignment.center,
    decoration: BoxDecoration(
      color: mint,
      borderRadius: BorderRadius.circular(14),
    ),
    child: const Text(
      'LT',
      style: TextStyle(color: navy, fontSize: 22, fontWeight: FontWeight.w800),
    ),
  );
}

class PortalHero extends StatelessWidget {
  const PortalHero({super.key});

  @override
  Widget build(BuildContext context) => Container(
    padding: const EdgeInsets.all(24),
    decoration: BoxDecoration(
      borderRadius: BorderRadius.circular(24),
      gradient: const LinearGradient(
        begin: Alignment.topLeft,
        end: Alignment.bottomRight,
        colors: [Color(0xff102f42), Color(0xff075e56)],
      ),
      boxShadow: const [
        BoxShadow(
          color: Color(0x20123c44),
          blurRadius: 18,
          offset: Offset(0, 8),
        ),
      ],
    ),
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        const Row(
          children: [
            Icon(Icons.circle, size: 9, color: mint),
            SizedBox(width: 8),
            Text(
              'ESPACE LOGISTIQUE',
              style: TextStyle(
                color: Color(0xff8ee6d5),
                fontSize: 11,
                fontWeight: FontWeight.w700,
                letterSpacing: 1.4,
              ),
            ),
          ],
        ),
        const SizedBox(height: 14),
        const Text.rich(
          TextSpan(
            children: [
              TextSpan(text: 'Chaque livraison a '),
              TextSpan(
                text: 'son histoire.',
                style: TextStyle(color: mint),
              ),
            ],
          ),
          style: TextStyle(
            color: Colors.white,
            fontSize: 30,
            height: 1.1,
            fontWeight: FontWeight.w800,
            letterSpacing: -1,
          ),
        ),
        const SizedBox(height: 10),
        const Text(
          'Retrouvez vos missions et transmettez votre position.',
          style: TextStyle(color: Color(0xffcce1e2), height: 1.4),
        ),
        const SizedBox(height: 18),
        Container(
          height: 126,
          width: double.infinity,
          padding: const EdgeInsets.all(10),
          decoration: BoxDecoration(
            color: const Color(0xffe6f1eb),
            borderRadius: BorderRadius.circular(14),
          ),
          child: const Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                'APERÇU DU TRAJET',
                style: TextStyle(
                  color: Color(0xff184b48),
                  fontSize: 10,
                  fontWeight: FontWeight.w800,
                  letterSpacing: 1,
                ),
              ),
              Expanded(
                child: CustomPaint(
                  painter: _RouteIllustration(),
                  size: Size.infinite,
                ),
              ),
              Text(
                'Illustration du parcours',
                style: TextStyle(color: Color(0xff285653), fontSize: 10),
              ),
            ],
          ),
        ),
      ],
    ),
  );
}

class _RouteIllustration extends CustomPainter {
  const _RouteIllustration();

  @override
  void paint(Canvas canvas, Size size) {
    final grid = Paint()
      ..color = const Color(0xffc7d9d5)
      ..strokeWidth = 1;
    for (double x = 0; x < size.width; x += 20) {
      canvas.drawLine(Offset(x, 0), Offset(x, size.height), grid);
    }
    for (double y = 0; y < size.height; y += 20) {
      canvas.drawLine(Offset(0, y), Offset(size.width, y), grid);
    }
    Offset p(double x, double y) => Offset(size.width * x, size.height * y);
    final route = Path()
      ..moveTo(p(.08, .78).dx, p(.08, .78).dy)
      ..cubicTo(
        p(.25, .85).dx,
        p(.25, .85).dy,
        p(.25, .3).dx,
        p(.25, .3).dy,
        p(.44, .5).dx,
        p(.44, .5).dy,
      )
      ..cubicTo(
        p(.65, .95).dx,
        p(.65, .95).dy,
        p(.65, .15).dx,
        p(.65, .15).dy,
        p(.92, .18).dx,
        p(.92, .18).dy,
      );
    canvas.drawPath(
      route,
      Paint()
        ..color = const Color(0xffa9d0c6)
        ..style = PaintingStyle.stroke
        ..strokeWidth = 9
        ..strokeCap = StrokeCap.round,
    );
    final dots = Paint()..color = teal;
    for (final metric in route.computeMetrics()) {
      for (double d = 0; d < metric.length; d += 9) {
        final point = metric.getTangentForOffset(d)!.position;
        canvas.drawCircle(point, 2, dots);
      }
    }
    for (final entry in [
      (p(.08, .78), teal),
      (p(.92, .18), const Color(0xffd38562)),
    ]) {
      canvas.drawCircle(entry.$1, 7, Paint()..color = Colors.white);
      canvas.drawCircle(entry.$1, 4.5, Paint()..color = entry.$2);
    }
  }

  @override
  bool shouldRepaint(covariant _RouteIllustration oldDelegate) => false;
}

class PortalCard extends StatelessWidget {
  const PortalCard({super.key, required this.child});
  final Widget child;

  @override
  Widget build(BuildContext context) => Container(
    width: double.infinity,
    padding: const EdgeInsets.all(20),
    decoration: BoxDecoration(
      color: Colors.white,
      border: Border.all(color: const Color(0xffe0e8eb)),
      borderRadius: BorderRadius.circular(20),
      boxShadow: const [
        BoxShadow(
          color: Color(0x080c2635),
          blurRadius: 18,
          offset: Offset(0, 6),
        ),
      ],
    ),
    child: child,
  );
}

class PortalFeature extends StatelessWidget {
  const PortalFeature({
    super.key,
    required this.icon,
    required this.title,
    required this.description,
    required this.onTap,
    this.color = teal,
    this.background = const Color(0xffd7f1e9),
  });
  final IconData icon;
  final String title;
  final String description;
  final VoidCallback onTap;
  final Color color;
  final Color background;

  @override
  Widget build(BuildContext context) => Material(
    color: Colors.white,
    elevation: 1,
    shadowColor: const Color(0x100c2635),
    shape: RoundedRectangleBorder(
      borderRadius: BorderRadius.circular(20),
      side: const BorderSide(color: Color(0xffe0e8eb)),
    ),
    child: InkWell(
      borderRadius: BorderRadius.circular(20),
      onTap: onTap,
      child: Padding(
        padding: const EdgeInsets.all(18),
        child: Row(
          children: [
            Container(
              width: 46,
              height: 46,
              decoration: BoxDecoration(
                color: background,
                borderRadius: BorderRadius.circular(14),
              ),
              child: Icon(icon, color: color),
            ),
            const SizedBox(width: 14),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    title,
                    style: const TextStyle(
                      color: ink,
                      fontSize: 17,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                  const SizedBox(height: 4),
                  Text(
                    description,
                    style: const TextStyle(color: muted, fontSize: 14),
                  ),
                ],
              ),
            ),
            const Icon(Icons.chevron_right, color: teal),
          ],
        ),
      ),
    ),
  );
}
