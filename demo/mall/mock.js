/* 가짜 API: 서버 없이 브라우저 안에서 쇼핑몰 4개 서비스(주문·상품·결제·재입고 알림)와 Kafka Saga를 흉내 낸다.
   상태는 localStorage에 저장해 세 화면이 공유한다(안 되면 메모리). */
(function () {
  const KEY = 'mock-mall-state-v5';
  const PAYMENT_LIMIT = 50000;
  const STEP_MS = 900; // Saga 한 단계(Kafka 이벤트 한 번)에 걸리는 시간

  const SEED = [
    ['TS100', '베이직 반팔 티셔츠', 'TOP', 19000, '면 100% 데일리 반팔', [['S','BLACK',5],['M','BLACK',10],['L','BLACK',0],['S','WHITE',3],['M','WHITE',0],['L','WHITE',8]]],
    ['HD200', '오버핏 후드 집업', 'TOP', 39000, '기모 안감 오버핏 후드', [['M','GRAY',4],['L','GRAY',0],['M','NAVY',6],['L','NAVY',2]]],
    ['JN300', '와이드 데님 팬츠', 'BOTTOM', 45000, '워싱 와이드 핏 청바지', [['28','BLUE',3],['30','BLUE',0],['32','BLUE',5]]],
    ['SH400', '옥스포드 레귤러 셔츠', 'TOP', 32000, '탄탄한 옥스포드 원단의 기본 셔츠', [['S','WHITE',4],['M','WHITE',0],['L','WHITE',6],['S','SKY',2],['M','SKY',5],['L','SKY',0]]],
    ['KN500', '케이블 라운드 니트', 'TOP', 42000, '도톰한 케이블 짜임 니트', [['M','IVORY',3],['L','IVORY',0],['M','CHARCOAL',5],['L','CHARCOAL',1]]],
    ['SL600', '세미와이드 슬랙스', 'BOTTOM', 36000, '구김이 적은 데일리 슬랙스', [['28','BLACK',5],['30','BLACK',2],['32','BLACK',0],['28','BEIGE',0],['30','BEIGE',4],['32','BEIGE',3]]],
    ['SK700', '플리츠 롱 스커트', 'BOTTOM', 29000, '찰랑이는 플리츠 롱 스커트', [['S','BLACK',3],['M','BLACK',0],['S','KHAKI',0],['M','KHAKI',2]]],
    ['JK800', '경량 패딩 점퍼', 'OUTER', 49000, '가볍고 따뜻한 경량 패딩', [['M','BLACK',2],['L','BLACK',0],['M','NAVY',4],['L','NAVY',3]]],
    ['CD900', '울 블렌드 니트 가디건', 'OUTER', 39000, '어디에나 걸치기 좋은 가디건', [['FREE','GRAY',6],['FREE','BROWN',0],['FREE','IVORY',2]]],
  ];

  const pad = (n) => String(n).padStart(2, '0');
  const now = (t) => { const d = new Date(t || Date.now()); return `${d.getFullYear()}-${pad(d.getMonth()+1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`; };
  const uuid = () => (crypto.randomUUID ? crypto.randomUUID() : 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => { const r = Math.random()*16|0; return (c === 'x' ? r : (r&3|8)).toString(16); }));

  const defaultSettings = () => ({ id: 1, sendMode: 'AUTO', minStock: 1, targetMode: 'ALL', channel: 'EMAIL' });

  function fresh() {
    const s = { products: {}, inventory: {}, images: {}, orders: [], orderEvents: [], productEvents: [], subs: [], notis: [], queue: [], seq: 1, settings: defaultSettings(), plans: {} };
    for (const [id, name, cat, price, desc, opts] of SEED) {
      s.products[id] = { productId: id, name, category: cat, price, description: desc, imageVersion: null };
      for (const [size, color, q] of opts) s.inventory[`${id}-${size}-${color}`] = { optionId: `${id}-${size}-${color}`, productId: id, size, color, quantity: q, updatedAt: now() };
    }
    // 상품 사진 (demo/mall/img)
    for (const id of ['HD200', 'SL600', 'TS100', 'KN500', 'SK700', 'JN300', 'SH400', 'JK800', 'CD900']) { s.images[id] = `img/${id}.jpg?v=2`; s.products[id].imageVersion = 1; }
    // 관리자 화면의 재입고 알림 현황이 비어 보이지 않도록 예시 신청 몇 건
    const t0 = Date.now() - 3 * 86400000;
    [['TS100-L-BLACK', '김민지', 'minji@example.com', 0], ['TS100-L-BLACK', '이준호', 'junho@example.com', 1], ['HD200-L-GRAY', '박서연', 'seoyeon@example.com', 2],
     ['SL600-32-BLACK', '최도윤', 'doyun@example.com', 2.5]].forEach(([oid, name, contact, d]) => {
      const i = s.inventory[oid]; const p = s.products[i.productId];
      s.subs.unshift({ id: s.seq++, optionId: oid, productId: p.productId, productName: p.name, size: i.size, color: i.color, customerName: name, contact, status: 'WAITING', createdAt: now(t0 + d * 86400000), notifiedAt: null });
    });
    return s;
  }

  let store = null;
  try { store = window.localStorage; store.setItem('__t', '1'); store.removeItem('__t'); } catch (e) { store = null; }
  let mem = null;
  function load() {
    if (store) { try { const raw = store.getItem(KEY); if (raw) { const v = JSON.parse(raw); v.settings = v.settings || defaultSettings(); v.plans = v.plans || {}; return v; } } catch (e) {} }
    return mem || (mem = fresh());
  }
  function save(s) { mem = s; if (store) { try { store.setItem(KEY, JSON.stringify(s)); } catch (e) {} } }

  /* ---------- Saga: 이벤트 큐를 시간 순서대로 처리 (페이지를 옮겨도 이어서 진행) ---------- */
  function emit(s, ev, delay) { s.queue.push({ due: Date.now() + (delay ?? STEP_MS), ev }); }
  const ev = (type, o, reason) => ({ eventId: uuid(), eventType: type, orderId: o.orderId, productId: o.productId, optionId: o.optionId, quantity: o.quantity, amount: o.amount, reason: reason ?? null });
  const logOrder = (s, source, e) => s.orderEvents.unshift({ id: s.seq++, source, ...e, createdAt: now() });
  const logProduct = (s, e) => s.productEvents.unshift({ id: s.seq++, ...e, createdAt: now() });
  const findOrder = (s, id) => s.orders.find((o) => o.orderId === id);

  function cancelOrder(s, o, reason) {
    if (!o || o.status === 'CANCELLED') return;
    o.status = 'CANCELLED'; o.reason = reason;
    const e = ev('OrderCancelled', o, reason);
    logOrder(s, 'ORDER_SERVICE', e); emit(s, { topic: 'mall-order-events', ...e });
  }

  function changeQuantity(s, item, q) {
    const before = item.quantity;
    item.quantity = q; item.updatedAt = now();
    if (before <= 0 && q > 0) {
      const e = { eventId: uuid(), eventType: 'StockRestocked', orderId: null, productId: item.productId, optionId: item.optionId, quantity: q, amount: null, reason: '재입고' };
      logProduct(s, e); emit(s, { topic: 'mall-stock-events', ...e });
    }
  }

  function handle(s, m) {
    if (m.topic === 'mall-order-events') {            // 상품 서비스
      logProduct(s, m);
      const o = { orderId: m.orderId, productId: m.productId, optionId: m.optionId, quantity: m.quantity, amount: m.amount };
      if (m.eventType === 'OrderCreated') {
        const item = s.inventory[m.optionId];
        if (item && item.quantity >= m.quantity) {
          item.quantity -= m.quantity; item.updatedAt = now();
          const r = ev('StockReserved', o); logProduct(s, r); emit(s, { topic: 'mall-stock-events', ...r });
        } else {
          const r = ev('StockFailed', o, '옵션 재고 부족'); logProduct(s, r); emit(s, { topic: 'mall-stock-events', ...r });
        }
      } else if (m.eventType === 'OrderCancelled') {
        if (!s.productEvents.some((e) => e.eventType === 'StockReserved' && e.orderId === m.orderId)) return;
        const item = s.inventory[m.optionId];
        if (item) changeQuantity(s, item, item.quantity + m.quantity);
        const r = ev('StockReleased', o); logProduct(s, r); emit(s, { topic: 'mall-stock-events', ...r });
      }
    } else if (m.topic === 'mall-stock-events') {
      if (m.eventType === 'StockRestocked') {          // 재입고 알림 서비스: 자동 발송 모드 + 최소 기준 이상일 때만
        const stock = m.quantity ?? 0;
        if (s.settings.sendMode === 'AUTO' && stock >= s.settings.minStock) sendAlerts(s, m.optionId, stock);
        return;
      }
      const o = findOrder(s, m.orderId);             // 주문 서비스
      logOrder(s, 'STOCK_SERVICE', m);
      if (m.eventType === 'StockReserved') {
        if (o && o.status === 'CREATED') { o.status = 'STOCK_RESERVED'; logOrder(s, 'ORDER_SERVICE', ev('StockReserved', o)); }
        // 결제 서비스
        const ok = m.amount <= PAYMENT_LIMIT;
        emit(s, { topic: 'mall-payment-events', ...ev(ok ? 'PaymentCompleted' : 'PaymentFailed', m, ok ? null : '결제 한도 초과') });
      } else if (m.eventType === 'StockFailed' || m.eventType === 'StockReleased') {
        cancelOrder(s, o, m.reason);
      }
    } else if (m.topic === 'mall-payment-events') {   // 주문 서비스
      const o = findOrder(s, m.orderId);
      logOrder(s, 'PAYMENT_SERVICE', m);
      if (m.eventType === 'PaymentCompleted') {
        if (o && o.status === 'STOCK_RESERVED') { o.status = 'COMPLETED'; logOrder(s, 'ORDER_SERVICE', ev('OrderCompleted', o)); }
      } else cancelOrder(s, o, m.reason);
    }
  }

  function alertMessage(sub, stock) {
    return `기다리시던 상품이 재입고되었어요!\n${sub.customerName}님, 신청하신 상품이 입고되었습니다.\n\n상품명: ${sub.productName}\n옵션: ${sub.size} / ${sub.color}\n현재 재고: ${stock}개\n\n준비된 수량 소진 시 다시 품절될 수 있습니다.`;
  }
  function sendAlerts(s, optionId, stock) {
    let targets = s.subs.filter((x) => x.optionId === optionId && x.status === 'WAITING').sort((a, b) => a.createdAt.localeCompare(b.createdAt) || a.id - b.id);
    if (s.settings.targetMode === 'FIFO' && targets.length > stock) targets = targets.slice(0, stock);
    for (const sub of targets) {
      const t = now();
      s.notis.unshift({ id: s.seq++, subscriptionId: sub.id, optionId: sub.optionId, productName: sub.productName, customerName: sub.customerName, contact: sub.contact,
        message: alertMessage(sub, stock), channel: 'EMAIL', result: 'SENT', simulated: true, errorMessage: null, sentAt: t, success: true });
      sub.status = 'SENT'; sub.notifiedAt = t;
    }
    return targets.length;
  }
  function alertStatus(s) {
    const info = {};
    for (const p of Object.values(s.products)) {
      const opts = optionsOf(s, p.productId); const colors = [...new Set(opts.map((o) => o.color))];
      for (const o of opts) info[o.optionId] = { productId: p.productId, productName: p.name, imageVersion: p.imageVersion, colors, quantity: o.quantity };
    }
    const byOption = new Map();
    [...s.subs].sort((a, b) => a.createdAt.localeCompare(b.createdAt) || a.id - b.id).forEach((x) => { if (!byOption.has(x.optionId)) byOption.set(x.optionId, []); byOption.get(x.optionId).push(x); });
    const rows = [];
    for (const [optionId, subs] of byOption) {
      const first = subs[0]; const i = info[optionId]; const waiting = subs.filter((x) => x.status === 'WAITING').length;
      const stock = i ? i.quantity : null; const expectedDate = s.plans[optionId] || null; const min = s.settings.minStock;
      const status = waiting === 0 ? 'DONE' : stock == null ? 'WAITING' : (stock <= 0 && !expectedDate) ? 'SOLD_OUT' : stock >= min ? 'READY' : 'WAITING';
      rows.push({ optionId, productId: i ? i.productId : first.productId, productName: i ? i.productName : first.productName, size: first.size, color: first.color,
        imageVersion: i ? i.imageVersion : null, colors: i ? i.colors : [first.color], currentStock: stock, subscriberCount: subs.length, waitingCount: waiting,
        firstRequestedAt: first.createdAt, lastRequestedAt: subs[subs.length - 1].createdAt, expectedDate, status });
    }
    rows.sort((a, b) => b.lastRequestedAt.localeCompare(a.lastRequestedAt));
    return { rows, settings: s.settings, productError: null };
  }

  function tick(s) {
    for (let guard = 0; guard < 200; guard++) {
      s.queue.sort((a, b) => a.due - b.due);
      if (!s.queue.length || s.queue[0].due > Date.now()) break;
      handle(s, s.queue.shift().ev);
    }
  }

  /* ---------- 조회 모델 ---------- */
  const optionsOf = (s, pid) => Object.values(s.inventory).filter((i) => i.productId === pid).sort((a, b) => a.optionId.localeCompare(b.optionId));
  const productResp = (s, p) => ({ ...p, options: optionsOf(s, p.productId).map((i) => ({ optionId: i.optionId, size: i.size, color: i.color, quantity: i.quantity })) });
  const products = (s) => Object.values(s.products).sort((a, b) => a.productId.localeCompare(b.productId)).map((p) => productResp(s, p));
  function optionDetail(s, id) {
    const i = s.inventory[id]; if (!i) return null; const p = s.products[i.productId];
    return { optionId: i.optionId, productId: i.productId, productName: p.name, size: i.size, color: i.color, price: p.price, quantity: i.quantity };
  }
  function stats(s) {
    const today = new Date(); today.setHours(0,0,0,0);
    const monthStart = new Date(today.getFullYear(), today.getMonth(), 1);
    const weekStart = new Date(today); weekStart.setDate(today.getDate() - ((today.getDay() + 6) % 7));
    let total = 0, cancelled = 0, completed = 0, inProgress = 0, revenue = 0, quantity = 0; const byProduct = {};
    for (const o of s.orders) {
      if (new Date(o.createdAt) < monthStart) continue; total++;
      if (o.status === 'CANCELLED') cancelled++;
      else if (o.status === 'COMPLETED') { completed++; revenue += o.amount; quantity += o.quantity;
        const b = byProduct[o.productId] || (byProduct[o.productId] = { productId: o.productId, orders: 0, quantity: 0, amount: 0 });
        b.orders++; b.quantity += o.quantity; b.amount += o.amount; }
      else inProgress++;
    }
    const weekly = [];
    for (let i = 0; i < 7; i++) {
      const d = new Date(weekStart); d.setDate(weekStart.getDate() + i);
      const key = `${d.getFullYear()}-${pad(d.getMonth()+1)}-${pad(d.getDate())}`;
      const list = s.orders.filter((o) => o.status === 'COMPLETED' && o.createdAt.slice(0, 10) === key);
      weekly.push({ date: key, orders: list.length, quantity: list.reduce((a, o) => a + o.quantity, 0), amount: list.reduce((a, o) => a + o.amount, 0) });
    }
    return { generatedAt: now(), monthOrders: total, monthCancelled: cancelled, monthCompleted: completed, monthInProgress: inProgress, monthRevenue: revenue, monthQuantity: quantity, byProduct: Object.values(byProduct), weekly };
  }
  function dashboard(s) {
    let totalOptions = 0, soldOutOptions = 0, soldOutProducts = 0, partial = 0, totalStock = 0;
    const list = Object.values(s.products);
    for (const p of list) {
      const opts = optionsOf(s, p.productId); const out = opts.filter((o) => o.quantity <= 0).length;
      totalOptions += opts.length; soldOutOptions += out; totalStock += opts.reduce((a, o) => a + Math.max(o.quantity, 0), 0);
      if (opts.length && out === opts.length) soldOutProducts++; else if (out > 0) partial++;
    }
    const orders = stats(s);
    const cats = ['TOP', 'BOTTOM', 'OUTER', 'ETC'].map((c) => ({ category: c, orders: 0, quantity: 0, amount: 0 }));
    for (const b of orders.byProduct) {
      const c = (s.products[b.productId] || {}).category || 'ETC';
      const t = cats.find((x) => x.category === c) || cats[3]; t.orders += b.orders; t.quantity += b.quantity; t.amount += b.amount;
    }
    return { products: { totalProducts: list.length, totalOptions, soldOutOptions, soldOutProducts, partialSoldOutProducts: partial, totalStock }, orders, categories: cats, orderError: null };
  }

  /* ---------- 라우터 ---------- */
  const json = (body, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
  const err = (status, message) => json({ status, error: message, message }, status);

  async function route(method, path, body, s, port) {
    let m;
    // 주문 서비스 (30400)
    if (path === '/orders/products' && method === 'GET') return json(products(s));
    if (path === '/orders/stats') return json(stats(s));
    if (path === '/orders/events') return json(s.orderEvents);
    if ((m = path.match(/^\/orders\/inventory\/(.+)$/))) { const d = optionDetail(s, decodeURIComponent(m[1])); return d ? json(d) : err(404, 'option not found'); }
    if ((m = path.match(/^\/orders\/([^/]+)\/cancel$/)) && method === 'POST') {
      const o = findOrder(s, decodeURIComponent(m[1]));
      if (!o) return err(404, 'order not found');
      if (o.status === 'CANCELLED') return err(409, '이미 취소된 주문입니다.');
      cancelOrder(s, o, '고객 주문 취소');
      return json(o);
    }
    if (path === '/orders' && method === 'GET') return json(s.orders);
    if (path === '/orders' && method === 'POST') {
      const b = JSON.parse(body || '{}');
      if (!b.optionId || !b.quantity || b.quantity < 1) return err(400, 'optionId, quantity(>=1) are required');
      const d = optionDetail(s, b.optionId); if (!d) return err(404, 'option not found: ' + b.optionId);
      const q = Number(b.quantity);
      const o = { orderId: uuid(), productId: d.productId, optionId: d.optionId, productName: d.productName, size: d.size, color: d.color, quantity: q, amount: d.price * q, status: 'CREATED', reason: null, createdAt: now() };
      s.orders.unshift(o);
      const e = ev('OrderCreated', o); logOrder(s, 'ORDER_SERVICE', e); emit(s, { topic: 'mall-order-events', ...e });
      return json(o);
    }
    // 상품 서비스 (30402)
    if (path === '/api/products' && method === 'GET') return json(products(s));
    if (path === '/api/products' && method === 'POST') {
      const b = JSON.parse(body || '{}');
      if (!b.productId || !String(b.productId).trim() || !b.name) return err(400, 'productId, name are required');
      const id = String(b.productId).trim(); const old = s.products[id];
      s.products[id] = { productId: id, name: b.name, category: b.category, price: Number(b.price) || 0, description: b.description, imageVersion: old ? old.imageVersion : null };
      for (const o of b.options || []) {
        const oid = `${id}-${o.size}-${o.color}`; const q = Math.max(Number(o.quantity) || 0, 0);
        if (s.inventory[oid]) changeQuantity(s, s.inventory[oid], q);
        else s.inventory[oid] = { optionId: oid, productId: id, size: o.size, color: o.color, quantity: q, updatedAt: now() };
      }
      return json(productResp(s, s.products[id]));
    }
    if ((m = path.match(/^\/api\/products\/([^/]+)\/image$/)) && method === 'POST') {
      const id = decodeURIComponent(m[1]); const p = s.products[id]; if (!p) return err(404, 'product not found');
      const file = body instanceof FormData ? body.get('file') : null;
      if (!file || !String(file.type).startsWith('image/')) return err(400, 'image file is required');
      if (file.size > 5 * 1024 * 1024) return err(413, 'image must be 5MB or smaller');
      s.images[id] = await new Promise((res) => { const r = new FileReader(); r.onload = () => res(r.result); r.readAsDataURL(file); });
      p.imageVersion = Date.now();
      return json(productResp(s, p));
    }
    if ((m = path.match(/^\/api\/products\/([^/]+)$/))) { const p = s.products[decodeURIComponent(m[1])]; return p ? json(productResp(s, p)) : err(404, 'product not found'); }
    if (path === '/api/stocks') { const r = {}; Object.keys(s.inventory).sort().forEach((k) => { r[k] = s.inventory[k].quantity; }); return json(r); }
    if (path === '/api/inventory' && method === 'GET') return json(Object.values(s.inventory).sort((a, b) => a.optionId.localeCompare(b.optionId)));
    if ((m = path.match(/^\/api\/inventory\/([^/]+)\/restock$/)) && method === 'POST') {
      const item = s.inventory[decodeURIComponent(m[1])]; const q = Number(JSON.parse(body || '{}').quantity);
      if (!(q > 0)) return err(400, 'quantity must be > 0'); if (!item) return err(404, 'option not found');
      changeQuantity(s, item, item.quantity + q); return json(item);
    }
    if ((m = path.match(/^\/api\/inventory\/([^/]+)$/))) {
      const id = decodeURIComponent(m[1]);
      if (method === 'POST') {
        const item = s.inventory[id]; const q = Number(JSON.parse(body || '{}').quantity);
        if (!(q >= 0)) return err(400, 'quantity must be >= 0'); if (!item) return err(404, 'option not found');
        changeQuantity(s, item, q); return json(item);
      }
      const d = optionDetail(s, id); return d ? json(d) : err(404, 'option not found');
    }
    if (path === '/api/events') return json(s.productEvents.slice(0, 200));
    if (path === '/api/dashboard') return json(dashboard(s));
    // 재입고 알림 서비스 (30404)
    if (path === '/api/alerts' && method === 'GET') return json(s.subs);
    if (path === '/api/alerts' && method === 'POST') {
      const b = JSON.parse(body || '{}');
      if (!b.optionId || !String(b.customerName || '').trim() || !String(b.contact || '').trim()) return err(400, 'optionId, customerName, contact are required');
      const d = optionDetail(s, b.optionId); if (!d) return err(404, 'option not found');
      if (d.quantity > 0) return err(409, `재고가 있는 옵션은 알림 신청할 수 없습니다. (현재 ${d.quantity}개)`);
      const contact = b.contact.trim();
      if (s.subs.some((x) => x.optionId === d.optionId && x.contact === contact && x.status === 'WAITING')) return err(409, '이미 알림 신청한 옵션입니다.');
      const sub = { id: s.seq++, optionId: d.optionId, productId: d.productId, productName: d.productName, size: d.size, color: d.color, customerName: b.customerName.trim(), contact, status: 'WAITING', createdAt: now(), notifiedAt: null };
      s.subs.unshift(sub); return json(sub);
    }
    if (path === '/api/notifications') return json(s.notis.slice(0, 200));
    if (path === '/api/status') return json(alertStatus(s));
    if ((m = path.match(/^\/api\/options\/([^/]+)\/plan$/)) && method === 'PUT') {
      const id = decodeURIComponent(m[1]); const d = JSON.parse(body || '{}').expectedDate || null;
      if (d) s.plans[id] = d; else delete s.plans[id];
      return json({ optionId: id, expectedDate: d });
    }
    if ((m = path.match(/^\/api\/options\/([^/]+)\/send$/)) && method === 'POST') {
      const id = decodeURIComponent(m[1]); const item = s.inventory[id];
      if (!item) return err(404, 'option not found: ' + id);
      if (item.quantity <= 0) return err(409, '재고가 0개인 옵션은 발송할 수 없습니다. 먼저 입고하세요.');
      return json({ optionId: id, sent: sendAlerts(s, id, item.quantity), stock: item.quantity });
    }
    if (path === '/api/settings' && method === 'GET') return json(s.settings);
    if (path === '/api/settings' && method === 'PUT') {
      const b = JSON.parse(body || '{}');
      if (b.sendMode !== 'AUTO' && b.sendMode !== 'MANUAL') return err(400, 'sendMode는 AUTO 또는 MANUAL 입니다.');
      if (b.targetMode !== 'ALL' && b.targetMode !== 'FIFO') return err(400, 'targetMode는 ALL 또는 FIFO 입니다.');
      const n = Number(b.minStock);
      if (!Number.isInteger(n) || n < 1 || n > 100) return err(400, '최소 발송 기준 재고는 1~100 사이여야 합니다.');
      s.settings = { id: 1, sendMode: b.sendMode, minStock: n, targetMode: b.targetMode, channel: 'EMAIL' };
      return json(s.settings);
    }
    return null;
  }

  const PORT_OF_PATH = (p) => (p.startsWith('/orders') ? 30400 : 30402);
  const realFetch = window.fetch.bind(window);
  window.fetch = async function (input, init) {
    const url = new URL(typeof input === 'string' ? input : input.url, location.href);
    let port = null, path = null, m;
    if ((m = url.pathname.match(/\/__svc\/(\d+)(\/.*)$/))) { port = Number(m[1]); path = m[2]; }
    else if ((m = url.pathname.match(/\/(orders|api)(\/.*)?$/)) && url.origin === location.origin) { path = m[0]; port = window.MOCK_PORT || PORT_OF_PATH(path); }
    if (!path) return realFetch(input, init);
    path = path.replace(/\/$/, '');
    const method = ((init && init.method) || 'GET').toUpperCase();
    await new Promise((r) => setTimeout(r, 120)); // 네트워크 지연 흉내
    const s = load(); tick(s);
    const res = await route(method, path, init && init.body, s, port);
    tick(s); save(s);
    return res || err(404, 'not found: ' + path);
  };

  window.MOCK_IMAGE = (pid) => { const s = load(); return s.images[pid] || ''; };
  window.MOCK_RESET = () => { mem = null; if (store) { try { store.removeItem(KEY); } catch (e) {} } location.reload(); };
  window.MOCK_PAGES = { 30400: 'index.html', 30402: 'product.html', 30404: 'alert.html' };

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

  // 가짜 API 안내 띠 (+ 초기화 버튼)
  document.addEventListener('DOMContentLoaded', () => {
    const bar = document.createElement('div');
    bar.setAttribute('role', 'note');
    bar.style.cssText = 'position:sticky;top:0;z-index:50;display:flex;flex-wrap:wrap;gap:8px 14px;align-items:center;justify-content:center;padding:8px 16px;background:#0f5257;color:#fff;font:14px/1.4 system-ui,sans-serif';
    bar.innerHTML = '<span>가짜 API 모드: 서버·Kafka 없이 브라우저 안에서 주문 Saga와 재입고 알림을 흉내 냅니다 (결제 한도 50,000원).</span>';
    const btn = document.createElement('button');
    btn.type = 'button'; btn.textContent = '데이터 초기화';
    btn.style.cssText = 'min-height:36px;padding:4px 14px;border-radius:999px;border:1px solid #fff;background:transparent;color:#fff;font:inherit;cursor:pointer';
    btn.addEventListener('click', () => window.MOCK_RESET());
    bar.appendChild(btn);
    document.body.prepend(bar);
  });
})();
