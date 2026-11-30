ID: P2-05
제목: platform/color — sRGB↔Lab, CIEDE2000, k-means 주색 측정
담당: Codex (gpt-6-sol), 리뷰: Claude Code
범위(소유 파일):
  backend/src/main/java/com/aifashion/platform/color/**
  backend/src/test/java/com/aifashion/platform/color/**
건드리지 않음: 다른 모든 파일 (build.gradle.kts 포함. 새 의존성 추가 금지)
의존: P1-03

만들 것 (순수 Java 25, 프레임워크 import 금지):
  - record Lab(double l, double a, double b)
  - record Rgb(int r, int g, int b): fromHex("#RRGGBB"), toHex(), 0..255 검증
  - final class ColorSpace: static Lab toLab(Rgb) (sRGB D65, 감마 해제 → XYZ → Lab), static Rgb toRgb(Lab) (범위 밖은 0..255로 자름)
  - final class DeltaE: static double ciede2000(Lab, Lab) (Sharma, Wu, Dalal 2005 공식, kL=kC=kH=1)
  - final class DominantColor: static List<ColorCluster> measure(BufferedImage image, Rectangle region, Predicate<Rgb> exclude, int k)
      - region 안의 픽셀을 최대 20,000개까지 균등 샘플링, exclude가 true인 픽셀(배경, 피부)은 뺀다
      - Lab 공간에서 k-means (k-means++ 초기화, 고정 시드 42로 결과 재현 가능, 최대 30회 반복)
      - 결과: record ColorCluster(Rgb rgb, Lab lab, double share) 리스트, share 내림차순, share 합 1.0
      - 남은 픽셀이 없으면 빈 리스트
  - static Predicate<Rgb> nearWhiteBackground(): 세 채널 모두 235 이상이면 제외 (흰 배경 상품 사진용)

수용 기준:
  - [ ] Sharma 2005 논문 표의 34개 테스트 쌍 전부에 대해 ciede2000 값이 소수 4자리까지 일치 (테스트 데이터를 코드에 넣을 것)
  - [ ] Lab 변환: #FFFFFF → L 100 (±0.01), #000000 → L 0, #FF0000 → (53.24, 80.09, 67.20) ±0.05
  - [ ] Rgb→Lab→Rgb 왕복이 무작위 1,000색에서 각 채널 ±1 이내
  - [ ] DominantColor: 60% 빨강 + 40% 파랑 합성 이미지 → 2개 군집, share 0.6/0.4 (±0.02), 흰 배경 제외 동작
  - [ ] 같은 입력 → 같은 출력 (시드 고정)
  - [ ] `./gradlew test` 전체 통과 (ArchitectureTests 포함)
참고: docs/IMAGE-PIPELINE.md §2.2 색상 보정, docs/QUALITY-GATES.md C1
