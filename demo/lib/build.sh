#!/bin/bash
# 원본 도서관 화면 3개를 복사해 가짜 API(mock.js)를 붙이고, 포트 기반 링크를 파일 링크로 바꾼다.
cd "$(dirname "$0")"; S=../..  # 저장소 루트
patch() { # src dst service desc
  sed -e "s|<head>|<head>\n<script>window.MOCK_SERVICE = '$3';</script>\n<script src=\"mock.js\"></script>|" \
      -e "s|a.href = \`\${location.protocol}//\${host}:\${a.dataset.port}/\`;|a.href = window.MOCK_PAGES[a.dataset.port];|" \
      -e "s|\`\${location.protocol}//\${host}:30500/?title=|\`request.html?title=|" \
      -e "s|prompt('반려 사유를 입력하세요.', '이미 유사 자료 다수 소장')|window.MOCK_PROMPT('반려 사유를 입력하세요.', '이미 유사 자료 다수 소장')|" \
      -e "0,/<\/title>/s|</title>|</title>\n<meta name=\"claude:search\" content=\"$4\">|" \
      "$S/$1/src/main/resources/static/index.html" > "$2"
}
patch lib-book index.html book "도서 통합정보시스템 데모의 자료 검색 화면. 서명·저자·ISBN으로 소장 도서를 찾고 사서가 소장 정보를 등록·수정합니다. 서버 대신 브라우저 안의 가짜 API로 동작합니다."
patch lib-request-saga request.html request "도서관 희망도서 신청 화면. 이용자가 책을 신청하고 사서가 승인하면 구매, 입고, 신청자 알림으로 이어지는 Saga를 가짜 API로 보여 줍니다."
patch lib-purchase-saga purchase.html purchase "도서관 희망도서 구매·예산 화면. 1권 한도와 남은 예산, 구매 내역과 입고 실패 시 구매 취소(보상) 이벤트를 가짜 API로 보여 줍니다."
