#!/bin/bash
# 원본 도서관 화면 3개를 복사해 가짜 API(mock.js)를 붙인다.
# 서비스 주소 `${location.protocol}//${host}:포트` 는 `/__svc/포트` 로 바꾸고, mock.js가 그 요청과 링크를 받아 처리한다.
cd "$(dirname "$0")"; S=../..  # 저장소 루트
patch() { # src dst port desc
  sed -e "s|<head>|<head>\n<script>window.MOCK_PORT = $3;</script>\n<script src=\"mock.js\"></script>|" \
      -e "s|\${location.protocol}//\${host}:|/__svc/|g" \
      -e "s|prompt('반려 사유를 입력하세요.', '이미 유사 자료 다수 소장')|window.MOCK_PROMPT('반려 사유를 입력하세요.', '이미 유사 자료 다수 소장')|" \
      -e "0,/<\/title>/s|</title>|</title>\n<meta name=\"claude:search\" content=\"$4\">|" \
      "$S/$1/src/main/resources/static/index.html" > "$2"
}
patch lib-book index.html 30501 "도서 통합정보시스템 데모의 자료 검색 화면. 서명·저자·주제 키워드로 소장 도서를 찾고 온라인으로 대출 신청(예약)하고 취소합니다. 서버 대신 브라우저 안의 가짜 API로 동작합니다."
patch lib-request-saga request.html 30500 "도서관 희망도서 신청 화면. 이용자가 책을 신청하고 사서가 승인하면 구매, 입고, 신청자 알림으로 이어지는 Saga를 가짜 API로 보여 줍니다."
patch lib-purchase-saga purchase.html 30503 "도서관 관리자 화면. 예산과 1권 한도, 구매 내역과 보상 이벤트, 소장 자료 등록·수정을 가짜 API로 보여 줍니다."
