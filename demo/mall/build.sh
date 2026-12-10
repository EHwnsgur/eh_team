#!/bin/bash
# 원본 화면 3개를 복사해 가짜 API(mock.js)를 붙이고, 포트 기반 링크를 파일 링크로 바꾼다.
cd "$(dirname "$0")"; S=../..  # 저장소 루트
patch() { # src dst desc
  sed -e 's|<head>|<head>\n<script src="mock.js"></script>|' \
      -e "s|a.href = \`\${location.protocol}//\${host}:\${a.dataset.port}/\`;|a.href = window.MOCK_PAGES[a.dataset.port];|" \
      -e "s|const imageUrl = (p) => .*|const imageUrl = (p) => window.MOCK_IMAGE(p.productId);|" \
      -e "s|alertLink.href = \`\${location.protocol}//\${host}:30404/?optionId=|alertLink.href = \`alert.html?optionId=|" \
      -e "0,/<\/title>/s|</title>|</title>\n<meta name=\"claude:search\" content=\"$3\">|" \
      "$S/$1/src/main/resources/static/index.html" > "$2"
}
patch mall-order-saga index.html "MSA 의류몰 데모의 쇼핑·주문 화면. 사이즈와 색상 옵션을 골라 주문하면 재고 차감, 결제, 보상 트랜잭션으로 이어지는 주문 Saga가 브라우저 안의 가짜 API로 진행됩니다."
patch mall-product product.html "MSA 의류몰 데모의 상품·재고 관리 화면. 옵션별 재고 입고, 상품 등록, 이벤트 로그와 거래 대시보드를 가짜 API로 보여 줍니다."
patch mall-restock-alert alert.html "MSA 의류몰 데모의 재입고 알림 화면. 품절 옵션에 알림을 신청하고 입고되면 자동 발송되는 흐름을 가짜 API로 보여 줍니다."
