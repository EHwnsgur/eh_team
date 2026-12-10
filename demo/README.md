# 가짜 API 데모 (서버·Kafka 없이 브라우저에서 보기)

각 서비스의 원래 화면(`src/main/resources/static/index.html`)을 그대로 쓰고,
서버 호출만 `mock.js`가 가로채서 브라우저 안에서 Saga를 흉내 냅니다.
발표·시연용이며, 실제 서비스 동작은 각 서비스의 코드가 기준입니다.

| 폴더 | 시스템 | 화면 |
|---|---|---|
| `mall/` | 의류 쇼핑몰 | `index.html` 쇼핑 & 주문 · `product.html` 상품·재고 관리 · `alert.html` 재입고 알림 |
| `lib/` | 도서 통합정보시스템 | `index.html` 자료 검색 · `request.html` 희망도서 · `purchase.html` 구매·예산 |

## 보는 법

브라우저 보안 때문에 파일을 더블클릭하면 화면 사이 이동이 안 될 수 있습니다. 간단한 정적 서버로 여세요.

```bash
cd demo/mall && python3 -m http.server 8000
```

그다음 http://localhost:8000 을 엽니다. 도서관은 `demo/lib`에서 같은 방법으로 엽니다.

- 데이터는 브라우저(localStorage)에만 저장됩니다. 화면 위 **데이터 초기화** 버튼으로 처음 상태로 돌아갑니다.
- 쇼핑몰: 결제 한도 50,000원. 도서관: 1권 한도 50,000원, 예산 200,000원.

## 원래 화면을 고친 뒤 다시 만들기

`.html` 파일은 `build.sh`가 원래 화면을 복사해 만든 것이니 직접 고치지 말고, 원래 화면을 고친 뒤 다시 만드세요.

```bash
demo/mall/build.sh && demo/lib/build.sh
```

서버 API를 바꿨다면 `mock.js`에도 같은 동작을 반영해야 합니다.
