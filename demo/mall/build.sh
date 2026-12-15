#!/bin/bash
# 원본 화면 3개를 복사해 가짜 API(mock.js)를 붙인다.
# 서비스 주소 `${location.protocol}//${host}:포트` 는 `/__svc/포트` 로 바꾸고, mock.js가 그 요청과 링크를 받아 처리한다.
cd "$(dirname "$0")"; S=../..  # 저장소 루트
patch() { # src dst port desc
  sed -e "s|<head>|<head>\n<script>window.MOCK_PORT = $3;</script>\n<script src=\"mock.js\"></script>|" \
      -e "s|const imageUrl = (p) => .*|const imageUrl = (p) => window.MOCK_IMAGE(p.productId);|" \
      -e "s|\${origin(30402)}/api/products/\${encodeURIComponent(productId)}/image?v=\${imageVersion}|\${window.MOCK_IMAGE(productId)}|" \
      -e "s|\${location.protocol}//\${host}:|/__svc/|g" \
      -e "0,/<\/title>/s|</title>|</title>\n<meta name=\"claude:search\" content=\"$4\">|" \
      "$S/$1/src/main/resources/static/index.html" > "$2"
}
patch mall-order-saga index.html 30400 "MSA 의류몰 데모의 쇼핑·주문 화면. 사이즈와 색상 옵션을 골라 주문하고 주문내역에서 취소하면 재고 차감, 결제, 보상 트랜잭션으로 이어지는 주문 Saga가 브라우저 안의 가짜 API로 진행됩니다."
patch mall-product product.html 30402 "MSA 의류몰 데모의 관리자 화면. 대시보드, 상품·재고 관리, 전체 주문과 Saga 이벤트, 재입고 알림 현황과 발송 설정을 가짜 API로 보여 줍니다."
patch mall-restock-alert alert.html 30404 "MSA 의류몰 데모의 재입고 알림 신청 화면. 품절 옵션에 알림을 신청하면 입고 후 설정에 따라 이메일 알림이 발송되는 흐름을 가짜 API로 보여 줍니다."
