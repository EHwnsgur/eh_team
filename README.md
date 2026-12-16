# eh_team — MSA 과제

- 팀명: 잘했조
- 팀원: 김준혁, 김채은

Spring Boot + Kafka(Strimzi) Saga 기반의 두 독립 시스템입니다. 수업 샘플(order-saga / stock-saga / payment-saga) 구성을 그대로 따릅니다.

## 1. 의류 쇼핑몰 (사이즈·색상 옵션별 재고 + 재입고 알림)

| 서비스 | 역할 | NodePort |
|---|---|---|
| `mall-order-saga` | 쇼핑 화면, 주문 생성, 주문 Saga | 30400 |
| `mall-product` | 상품·옵션별 재고, 재고 차감/복구, 재입고 이벤트, 상품 이미지 | 30402 |
| `mall-payment-saga` | 결제 승인/실패 (50,000원 초과 시 실패) | 30403 |
| `mall-restock-alert` | 품절 옵션 재입고 알림 신청·자동 발송 | 30404 |

배포 방법: [배포가이드.md](배포가이드.md)

## 2. 도서 통합정보시스템 (희망도서 신청 워크플로우)

| 서비스 | 역할 | NodePort |
|---|---|---|
| `lib-request-saga` | 희망도서 신청, 사서 승인/반려, Saga 상태 관리, 신청자 알림 | 30500 |
| `lib-book` | 도서 검색, 소장 정보 관리, 희망도서 입고 | 30501 |
| `lib-purchase-saga` | 예산 내 구매, 입고 실패 시 구매 취소(예산 복구) | 30503 |

배포 방법: [도서관_배포가이드.md](도서관_배포가이드.md)

## 공통

- 서비스별 독립 Maven 프로젝트 (Spring Boot 4.0.x, Java 17)
- 각 폴더: `Dockerfile`, `k8s.yaml`(Deployment + NodePort), Kafka 토픽 yaml
- 이미지: `ehwnsgur/<서비스명>:latest`
- DB: 시스템별 전용 MySQL StatefulSet + PVC (쇼핑몰 `mall-mysql` 30101, 도서관 `lib-mysql` 30105)
- 테스트: 각 폴더에서 `./mvnw test` (H2 메모리 DB, Kafka 없이 실행)
