/* 가짜 API: 서버 없이 브라우저 안에서 도서관 3개 서비스(희망도서·도서·구매)와 Kafka Saga를 흉내 낸다.
   상태는 localStorage에 저장해 세 화면이 공유한다(안 되면 메모리). */
(function () {
  const KEY = 'mock-lib-state-v3'; // v3: 온라인 대출 신청(예약)
  const PER_BOOK_LIMIT = 50000, TOTAL_BUDGET = 200000;
  const STEP_MS = 900; // Saga 한 단계(Kafka 이벤트 한 번)에 걸리는 시간
  const NEW_ARRIVAL = '1층 신착도서 코너';

  const SEED = [
    ['9788900000011', '쿠버네티스 첫걸음', '김도윤', '한빛누리', 2024, '기술과학', '004.5-김25', '2층 디지털자료실', 3, '쿠버네티스, 컨테이너, 도커, 클라우드, 데브옵스'],
    ['9788900000028', '스프링 부트 실전 가이드', '이서준', '코드북스', 2023, '기술과학', '005.1-이54', '2층 디지털자료실', 2, '스프링, 자바, 백엔드, 웹 개발'],
    ['9788900000035', '마이크로서비스 설계 패턴', '박하린', '코드북스', 2022, '기술과학', '005.1-박94', '2층 디지털자료실', 2, '마이크로서비스, MSA, 사가, 아키텍처, 백엔드'],
    ['9788900000042', '데이터베이스 기초', '정민호', '한빛누리', 2021, '기술과학', '005.7-정38', '2층 디지털자료실', 1, '데이터베이스, SQL, MySQL, 데이터 모델링'],
    ['9788900000059', '바람이 머무는 도시', '한유진', '솔빛문고', 2023, '문학', '813.7-한64', '1층 문학자료실', 4, '소설, 한국 소설, 장편소설'],
    ['9788900000066', '조선의 하루', '윤재희', '역사마루', 2020, '역사', '911-윤22', '3층 인문자료실', 2, '조선, 한국사, 생활사'],
    ['9788900000073', '생각의 정리법', '최지안', '솔빛문고', 2022, '철학', '100-최79', '3층 인문자료실', 1, '사고법, 글쓰기, 자기계발'],
    ['9788900000080', '별을 그리는 과학', '서하늘', '과학별', 2024, '자연과학', '440-서92', '3층 과학자료실', 2, '천문학, 우주, 별, 과학 교양'],
    ['9788900000097', '마케팅 원론 첫걸음', '오세린', '비즈온', 2023, '사회과학', '325.5-오54', '3층 사회과학자료실', 3, '마케팅, 시장조사, 4P, 소비자'],
    ['9788900000103', '브랜드는 어떻게 기억되는가', '강도현', '비즈온', 2022, '사회과학', '325.57-강24', '3층 사회과학자료실', 2, '마케팅, 브랜딩, 브랜드 전략'],
    ['9788900000110', '데이터로 하는 디지털 마케팅', '임수아', '코드북스', 2024, '사회과학', '325.5-임56', '3층 사회과학자료실', 2, '마케팅, 디지털 마케팅, 퍼포먼스 마케팅, 데이터 분석, SNS'],
    ['9788900000127', '소비자 심리 읽기', '문가온', '솔빛문고', 2021, '사회과학', '325.5-문11', '3층 사회과학자료실', 1, '마케팅, 소비자 행동, 심리학'],
    ['9788900000134', '카피라이팅 실전 노트', '배지후', '한빛누리', 2023, '사회과학', '326.1-배79', '3층 사회과학자료실', 2, '광고, 카피라이팅, 마케팅, 글쓰기'],
    ['9788900000141', '스타트업 경영 입문', '홍예준', '비즈온', 2024, '사회과학', '325-홍64', '3층 사회과학자료실', 2, '경영, 창업, 스타트업, 사업계획'],
  ];

  const pad = (n) => String(n).padStart(2, '0');
  const now = () => { const d = new Date(); return `${d.getFullYear()}-${pad(d.getMonth()+1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`; };
  const uuid = () => (crypto.randomUUID ? crypto.randomUUID() : 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => { const r = Math.random()*16|0; return (c === 'x' ? r : (r&3|8)).toString(16); }));
  const won = (n) => Number(n).toLocaleString('ko-KR');
  const normIsbn = (s) => (s == null ? '' : String(s).replace(/[-\s]/g, '').trim());

  function fresh() {
    const s = { books: {}, loans: [], requests: [], notis: [], purchases: [], ev: { request: [], book: [], purchase: [] }, queue: [], seq: 1 };
    for (const [isbn, title, author, publisher, pubYear, category, callNumber, location, copies, keywords] of SEED) {
      s.books[isbn] = { isbn, title, author, publisher, pubYear, category, keywords, callNumber, location, copies, source: '기본 소장', createdAt: now(), updatedAt: now() };
    }
    return s;
  }

  let store = null;
  try { store = window.localStorage; store.setItem('__t', '1'); store.removeItem('__t'); } catch (e) { store = null; }
  let mem = null;
  function load() {
    if (store) { try { const raw = store.getItem(KEY); if (raw) { const v = JSON.parse(raw); v.loans = v.loans || []; return v; } } catch (e) {} }
    return mem || (mem = fresh());
  }
  function save(s) { mem = s; if (store) { try { store.setItem(KEY, JSON.stringify(s)); } catch (e) {} } }

  /* ---------- Saga ---------- */
  const evOf = (r, type, reason) => ({ eventId: uuid(), eventType: type, requestId: r.requestId, isbn: r.isbn, title: r.title, author: r.author, publisher: r.publisher, price: r.price, reason: reason ?? null });
  const next = (e, type, reason) => ({ ...e, eventId: uuid(), eventType: type, reason: reason ?? null });
  const log = (s, svc, source, e) => s.ev[svc].unshift({ id: s.seq++, source, eventId: e.eventId, eventType: e.eventType, requestId: e.requestId, isbn: e.isbn, title: e.title, price: e.price, reason: e.reason, createdAt: now() });
  const emit = (s, topic, e) => s.queue.push({ due: Date.now() + STEP_MS, topic, e });
  const findReq = (s, id) => s.requests.find((r) => r.requestId === id);
  const setStatus = (r, st, reason) => { r.status = st; r.statusReason = reason ?? null; r.updatedAt = now(); };
  const sumPurchased = (s) => s.purchases.filter((p) => p.status === 'PURCHASED').reduce((a, p) => a + p.price, 0);

  function cancelReq(s, r, reason) {
    if (!r || (r.status !== 'APPROVED' && r.status !== 'PURCHASED')) return;
    setStatus(r, 'CANCELLED', reason); log(s, 'request', 'REQUEST_SERVICE', evOf(r, 'RequestCancelled', reason));
  }

  function handle(s, topic, e) {
    if (topic === 'lib-request-events' && e.eventType === 'RequestApproved') {      // 구매 서비스
      log(s, 'purchase', 'REQUEST_SERVICE', e);
      const price = e.price || 0, remaining = TOTAL_BUDGET - sumPurchased(s);
      let result;
      if (price > PER_BOOK_LIMIT) result = next(e, 'PurchaseFailed', `1권 구매 한도(${won(PER_BOOK_LIMIT)}원) 초과`);
      else if (price > remaining) result = next(e, 'PurchaseFailed', `도서 구입 예산 부족 (남은 예산 ${won(remaining)}원)`);
      else {
        s.purchases.unshift({ requestId: e.requestId, isbn: e.isbn, title: e.title, price, status: 'PURCHASED', reason: null, createdAt: now(), cancelledAt: null });
        result = next(e, 'PurchaseCompleted');
      }
      log(s, 'purchase', 'PURCHASE_SERVICE', result); emit(s, 'lib-purchase-events', result);
    } else if (topic === 'lib-purchase-events') {
      // 희망도서 서비스
      log(s, 'request', 'PURCHASE_SERVICE', e);
      const r = findReq(s, e.requestId);
      if (e.eventType === 'PurchaseCompleted') { if (r && r.status === 'APPROVED') setStatus(r, 'PURCHASED'); }
      else if (e.eventType === 'PurchaseFailed') cancelReq(s, r, '구매 실패: ' + e.reason);
      else if (e.eventType === 'PurchaseCancelled') cancelReq(s, r, e.reason);
      // 도서 서비스: 구매 완료된 책 입고
      if (e.eventType === 'PurchaseCompleted') {
        log(s, 'book', 'PURCHASE_SERVICE', e);
        const isbn = normIsbn(e.isbn); let result;
        if (!/^\d{13}$/.test(isbn)) result = next(e, 'ShelveFailed', 'ISBN 형식 오류(13자리 숫자가 아님)로 소장 등록 불가');
        else {
          let b = s.books[isbn];
          if (b) { b.copies += 1; b.updatedAt = now(); }
          else b = s.books[isbn] = { isbn, title: e.title, author: e.author, publisher: e.publisher, pubYear: null, category: '신착', keywords: null, callNumber: '신착-' + isbn.slice(9), location: NEW_ARRIVAL, copies: 1, source: '희망도서', createdAt: now(), updatedAt: now() };
          result = next(e, 'BookShelved', `${b.location} · ${b.callNumber}`);
        }
        log(s, 'book', 'BOOK_SERVICE', result); emit(s, 'lib-book-events', result);
      }
    } else if (topic === 'lib-book-events') {
      // 희망도서 서비스
      log(s, 'request', 'BOOK_SERVICE', e);
      if (e.eventType === 'BookShelved') {
        const r = findReq(s, e.requestId);
        if (r && r.status === 'PURCHASED') {
          setStatus(r, 'SHELVED', e.reason);
          const message = `[도서관 알림] ${r.applicantName}님, 신청하신 희망도서 「${r.title}」가 입고되었습니다. 위치: ${e.reason}`;
          s.notis.unshift({ id: s.seq++, requestId: r.requestId, applicantName: r.applicantName, contact: r.contact, message, sentAt: now() });
          setStatus(r, 'NOTIFIED', e.reason); log(s, 'request', 'REQUEST_SERVICE', evOf(r, 'NoticeSent', e.reason));
        }
      }
      // 구매 서비스: 입고 실패 → 구매 취소(예산 복구) 보상
      if (e.eventType === 'ShelveFailed') {
        log(s, 'purchase', 'BOOK_SERVICE', e);
        const p = s.purchases.find((x) => x.requestId === e.requestId);
        if (p && p.status !== 'CANCELLED') {
          p.status = 'CANCELLED'; p.reason = e.reason; p.cancelledAt = now();
          const result = next(e, 'PurchaseCancelled', '입고 실패로 구매 취소: ' + e.reason);
          log(s, 'purchase', 'PURCHASE_SERVICE', result); emit(s, 'lib-purchase-events', result);
        }
      }
    }
  }

  function tick(s) {
    for (let guard = 0; guard < 200; guard++) {
      s.queue.sort((a, b) => a.due - b.due);
      if (!s.queue.length || s.queue[0].due > Date.now()) break;
      const m = s.queue.shift(); handle(s, m.topic, m.e);
    }
  }

  /* ---------- 라우터 ---------- */
  const json = (body, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
  const err = (status, message) => json({ status, error: message, message }, status);
  const blank = (v) => v == null || String(v).trim() === '';
  // 도서명·저자·출판사·ISBN·분류·주제 키워드에서 찾고, 띄어 쓴 단어는 모두 들어 있어야 한다
  function search(s, q, cat) {
    const terms = (q || '').trim().toLowerCase().split(/\s+/).filter(Boolean); cat = (cat || '').trim();
    return Object.values(s.books).filter((b) => {
      const text = [b.title, b.author, b.publisher, b.isbn, b.category, b.keywords].filter(Boolean).join(' ').toLowerCase();
      return (!cat || b.category === cat) && terms.every((t) => text.includes(t));
    }).sort((a, b) => a.title.localeCompare(b.title, 'ko')).map((b) => withReserved(s, b));
  }
  const reservedOf = (s, isbn) => s.loans.filter((l) => l.isbn === isbn && l.status === 'RESERVED').length;
  const withReserved = (s, b) => ({ ...b, reservedCount: reservedOf(s, b.isbn) });

  function route(method, path, query, body, s, port) {
    let m;
    const b = () => JSON.parse(body || '{}');
    // 희망도서 서비스 (30500)
    if (path === '/requests' && method === 'GET') return json(s.requests);
    if (path === '/requests' && method === 'POST') {
      const r = b();
      if (blank(r.isbn) || blank(r.title) || blank(r.applicantName) || blank(r.contact)) return err(400, 'isbn, title, applicantName, contact are required');
      if (r.price == null || r.price === '' || Number(r.price) < 0) return err(400, 'price must be >= 0');
      const isbn = normIsbn(r.isbn), owned = s.books[isbn];
      if (owned) return err(409, `이미 소장 중인 도서입니다: ${owned.location} ${owned.callNumber}`);
      if (s.requests.some((x) => x.isbn === isbn && ['REQUESTED', 'APPROVED', 'PURCHASED'].includes(x.status))) return err(409, '같은 도서의 희망도서 신청이 이미 진행 중입니다.');
      const req = { requestId: uuid(), isbn, title: r.title.trim(), author: r.author, publisher: r.publisher, price: Number(r.price) || 0, applicantName: r.applicantName.trim(), contact: r.contact.trim(), requestReason: r.reason, status: 'REQUESTED', statusReason: null, createdAt: now(), updatedAt: now() };
      s.requests.unshift(req); log(s, 'request', 'REQUEST_SERVICE', evOf(req, 'RequestCreated'));
      return json(req);
    }
    if ((m = path.match(/^\/requests\/([^/]+)\/(approve|reject)$/)) && method === 'POST') {
      const r = findReq(s, decodeURIComponent(m[1]));
      if (!r) return err(404, 'request not found');
      if (r.status !== 'REQUESTED') return err(409, `현재 상태(${r.status})에서는 처리할 수 없습니다.`);
      if (m[2] === 'approve') {
        setStatus(r, 'APPROVED'); const e = evOf(r, 'RequestApproved');
        log(s, 'request', 'REQUEST_SERVICE', e); emit(s, 'lib-request-events', e);
      } else {
        const reason = (body && b().reason) || '사서 반려';
        setStatus(r, 'REJECTED', blank(reason) ? '사서 반려' : reason); log(s, 'request', 'REQUEST_SERVICE', evOf(r, 'RequestRejected', r.statusReason));
      }
      return json(r);
    }
    if (path === '/requests/notifications') return json(s.notis.slice(0, 200));
    if (path === '/requests/events') return json(s.ev.request.slice(0, 200));
    if (path === '/requests/books') return json(search(s, query.get('q'), ''));
    // 도서 서비스 (30501)
    if (path === '/api/books' && method === 'GET') return json(search(s, query.get('q'), query.get('category')));
    if (path === '/api/books' && method === 'POST') {
      const x = b(), isbn = normIsbn(x.isbn);
      if (!isbn || blank(x.title)) return err(400, 'isbn, title are required');
      if (s.books[isbn]) return err(409, 'already registered: ' + isbn);
      s.books[isbn] = { ...x, isbn, copies: Math.max(Number(x.copies) || 1, 1), source: '기본 소장', createdAt: now(), updatedAt: now() };
      return json(withReserved(s, s.books[isbn]));
    }
    if ((m = path.match(/^\/api\/books\/([^/]+)$/))) {
      const isbn = normIsbn(decodeURIComponent(m[1])), old = s.books[isbn];
      if (!old) return err(404, 'book not found: ' + isbn);
      if (method === 'PUT') {
        const x = b(); if (Number(x.copies) < 0) return err(400, 'copies must be >= 0');
        const rc = reservedOf(s, isbn); if (Number(x.copies) < rc) return err(400, `copies must be >= reserved loans (${rc})`);
        s.books[isbn] = { ...x, isbn, copies: Number(x.copies) || 0, source: old.source, createdAt: old.createdAt, updatedAt: now() };
        return json(withReserved(s, s.books[isbn]));
      }
      return json(withReserved(s, old));
    }
    if (path === '/api/loans' && method === 'GET') return json([...s.loans].sort((a, b) => b.createdAt.localeCompare(a.createdAt)));
    if (path === '/api/loans' && method === 'POST') {
      const x = b();
      if (blank(x.borrowerName) || blank(x.contact)) return err(400, '이름과 연락처를 입력하세요.');
      const isbn = normIsbn(x.isbn), book = s.books[isbn];
      if (!book) return err(404, '소장하지 않은 도서입니다: ' + isbn);
      if (book.copies - reservedOf(s, isbn) <= 0) return err(409, '대출 가능한 권수가 없습니다.');
      const loan = { loanId: uuid(), isbn, title: book.title, borrowerName: x.borrowerName.trim(), contact: x.contact.trim(), status: 'RESERVED', createdAt: now(), cancelledAt: null };
      s.loans.unshift(loan); return json(loan);
    }
    if ((m = path.match(/^\/api\/loans\/([^/]+)\/cancel$/)) && method === 'POST') {
      const loan = s.loans.find((l) => l.loanId === decodeURIComponent(m[1]));
      if (!loan) return err(404, '대출 신청을 찾을 수 없습니다: ' + m[1]);
      if (loan.status !== 'RESERVED') return err(409, '이미 취소된 대출 신청입니다.');
      loan.status = 'CANCELLED'; loan.cancelledAt = now(); return json(loan);
    }
    // 구매 서비스 (30503)
    if (path === '/api/purchases') return json(s.purchases);
    if (path === '/api/budget') { const used = sumPurchased(s); return json({ total: TOTAL_BUDGET, used, remaining: TOTAL_BUDGET - used, perBookLimit: PER_BOOK_LIMIT }); }
    // 도서 서비스와 구매 서비스는 같은 /api/events 주소를 쓴다: 포트로 나눔
    if (path === '/api/events') return json((port === 30503 ? s.ev.purchase : s.ev.book).slice(0, 200));
    return null;
  }

  const realFetch = window.fetch.bind(window);
  window.fetch = async function (input, init) {
    const url = new URL(typeof input === 'string' ? input : input.url, location.href);
    let port = null, path = null, m;
    if ((m = url.pathname.match(/\/__svc\/(\d+)(\/.*)$/))) { port = Number(m[1]); path = m[2]; }
    else if ((m = url.pathname.match(/\/(requests|api)(\/.*)?$/)) && url.origin === location.origin) { path = m[0]; port = window.MOCK_PORT; }
    if (!path) return realFetch(input, init);
    path = path.replace(/\/$/, '');
    const method = ((init && init.method) || 'GET').toUpperCase();
    await new Promise((r) => setTimeout(r, 120)); // 네트워크 지연 흉내
    const s = load(); tick(s);
    const res = route(method, path, url.searchParams, init && init.body, s, port);
    tick(s); save(s);
    return res || err(404, 'not found: ' + path);
  };

  // 뷰어가 prompt()를 막으면 기본 사유로 반려
  window.MOCK_PROMPT = (msg, def) => {
    const t = Date.now(); let r = null;
    try { r = window.prompt(msg, def); } catch (e) { return def; }
    return r === null && Date.now() - t < 50 ? def : r;
  };
  window.MOCK_RESET = () => { mem = null; if (store) { try { store.removeItem(KEY); } catch (e) {} } location.reload(); };
  window.MOCK_PAGES = { 30500: 'request.html', 30501: 'index.html', 30503: 'purchase.html' };

  // 서비스 포트 링크(/__svc/포트/...)를 같은 폴더의 데모 화면으로 연결
  const pageUrl = (href) => {
    const u = new URL(href, location.href); const m = u.pathname.match(/\/__svc\/(\d+)\/?$/);
    return m && window.MOCK_PAGES[m[1]] ? window.MOCK_PAGES[m[1]] + u.search + u.hash : null;
  };
  document.addEventListener('click', (e) => {
    const a = e.target.closest && e.target.closest('a[href]'); if (!a) return;
    const to = pageUrl(a.getAttribute('href')); if (to) { e.preventDefault(); location.href = to; }
  }, true);

  // 미리보기 창처럼 확인 대화상자가 막힌 곳에서는 '확인'으로 진행
  const nativeConfirm = window.confirm && window.confirm.bind(window);
  window.confirm = (msg) => { try { const t = Date.now(); const r = nativeConfirm(msg); return r || Date.now() - t < 50; } catch (e) { return true; } };

  document.addEventListener('DOMContentLoaded', () => {
    const bar = document.createElement('div');
    bar.setAttribute('role', 'note');
    bar.style.cssText = 'position:sticky;top:0;z-index:50;display:flex;flex-wrap:wrap;gap:8px 14px;align-items:center;justify-content:center;padding:8px 16px;background:#1f3a5f;color:#fff;font:14px/1.4 system-ui,sans-serif';
    bar.innerHTML = '<span>가짜 API 모드: 서버·Kafka 없이 브라우저 안에서 희망도서 Saga를 흉내 냅니다 (1권 한도 50,000원 · 예산 200,000원).</span>';
    const btn = document.createElement('button');
    btn.type = 'button'; btn.textContent = '데이터 초기화';
    btn.style.cssText = 'min-height:36px;padding:4px 14px;border-radius:999px;border:1px solid #fff;background:transparent;color:#fff;font:inherit;cursor:pointer';
    btn.addEventListener('click', () => window.MOCK_RESET());
    bar.appendChild(btn);
    document.body.prepend(bar);
  });
})();
