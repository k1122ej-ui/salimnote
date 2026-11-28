/* ================= 안드로이드 앱 연동 · 카드·은행 알림 자동 수집 =================
   안드로이드 앱(WebView)에서만 동작한다. 브라우저에서는 window.SalimNative 가 없어
   관련 UI가 나오지 않고 기존 웹앱과 똑같이 동작한다.
   알림 원문은 앱(Java) 쪽에서 읽어 JSON으로 넘겨 주고, 분류·결제수단은 여기서 붙인다. */
const NATIVE = (typeof window !== 'undefined' && window.SalimNative) ? window.SalimNative : null;
const NOTIF_SEEN_KEY = 'gagebu.notif.seen.v1';
const NOTIF_LOG_KEY = 'gagebu.notif.log.v1';

function nativeCall(name, fallback) {
  if (!NATIVE || typeof NATIVE[name] !== 'function') return fallback;
  try { return NATIVE[name](); } catch (e) { return fallback; }
}
function notifEnabled() { return !!nativeCall('isEnabled', false); }
function notifJson(key) {
  try { const v = JSON.parse(localStorage.getItem(key) || '[]'); return Array.isArray(v) ? v : []; } catch (e) { return []; }
}
function notifWrite(key, arr) { try { localStorage.setItem(key, JSON.stringify(arr)); } catch (e) {} }
function notifRecent() { return notifJson(NOTIF_LOG_KEY).slice(-6).reverse(); }
let __notifWasOn = NATIVE ? notifEnabled() : null;

function androidNotifChipHTML() {
  if (!NATIVE) return '';
  return `<button class="chip" data-act="notifToggle">${icon('bell')} 알림 수집</button>`;
}

function androidNotifCardHTML() {
  if (!NATIVE) return '';
  const on = notifEnabled();
  const recent = notifRecent();
  const rows = recent.length ? recent.map(r => {
    const a = r.accountId ? accById(r.accountId) : null;
    const day = String(r.date || '').slice(5).replace('-', '/');
    return `<div class="set-row">
      <span class="si">${icon(r.type === 'income' ? 'refresh' : 'checkcard')}</span>
      <span class="st"><b>${esc(r.merchant || '알림 결제')}</b><span>${esc(day)} · ${esc(r.app || '알림')}${a ? ' · ' + esc(a.name) : ''}</span></span>
      <span class="num" style="font-weight:800;font-size:13px;color:${r.type === 'income' ? 'var(--emerald)' : 'var(--text)'}">${r.type === 'income' ? '+' : '-'}${fmt(r.amount)}</span>
    </div>`;
  }).join('') : '<div class="hint" style="padding:0 2px 10px">아직 자동으로 담긴 내역이 없어요.</div>';
  return `<div class="card">
      <div class="card-head"><h3>카드·은행 알림 자동 수집</h3></div>
      <button class="set-row" data-act="notifToggle"><span class="si">${icon('bell')}</span>
        <span class="st"><b>알림 자동 수집</b><span>${on ? '켜짐 · 결제·입금 알림이 오면 자동으로 기록해요' : '꺼짐 · 눌러서 알림 접근을 허용해 주세요'}</span></span>
        <span class="switch ${on ? 'on' : ''}"></span></button>
      <div class="btn-row" style="padding:2px 0 10px">
        <button type="button" class="btn" data-act="notifNow">${icon('refresh')} 지금 확인</button>
        <button type="button" class="btn" data-act="notifTest">${icon('check')} 샘플 알림 테스트</button>
      </div>
      <p class="hint" style="padding:0 2px 6px">최근 자동 수집</p>
      ${rows}
      <p class="hint" style="padding:8px 2px 2px">삼성·샤오미 등 일부 폰은 설정 → 배터리 → 살림노트를 '제한 없음'으로 두면 알림 수집이 더 안정적이에요.</p>
    </div>`;
}

function importNotifPayload(text) {
  let list = [];
  try { list = typeof text === 'string' ? JSON.parse(text) : (text || []); } catch (e) { list = []; }
  if (!Array.isArray(list) || !list.length) return 0;
  const seen = new Set(notifJson(NOTIF_SEEN_KEY));
  const added = [];
  const log = notifJson(NOTIF_LOG_KEY);
  for (const it of list) {
    if (!it || !it.key || seen.has(it.key)) continue;
    seen.add(it.key);
    let amount = Math.round(Number(it.amount) || 0);
    if (!amount) {
      const m = String(it.body || '').match(/([\d,.]+)\s*원/);
      amount = m ? numOf(m[1]) : 0;
    }
    if (!(amount > 0)) continue;
    const merchant = String(it.merchant || '').trim().slice(0, 40) || String(it.body || '').trim().slice(0, 40) || '알림 결제';
    const type = it.cancel ? 'income' : (it.type === 'income' ? 'income' : 'expense');
    const dateSrc = String(it.postedAt || '');
    const date = /^\d{4}-\d{2}-\d{2}/.test(dateSrc) ? dateSrc.slice(0, 10) : TODAY;
    const hint = [merchant, it.brand, it.title, it.appLabel].filter(Boolean).join(' ');
    const categoryId = it.cancel ? 'refund' : detectCategory(hint, type);
    const accountId = detectAccount(hint) || defaultAccFor(type);
    const tx = addTx({
      type, amount, date, categoryId, accountId, memo: merchant,
      source: 'notif', notifKey: it.key, notifApp: it.appLabel || it.pkg || ''
    });
    added.push(tx);
    log.push({ amount, merchant, type, date, accountId, app: it.appLabel || '', at: Date.now() });
  }
  notifWrite(NOTIF_SEEN_KEY, Array.from(seen).slice(-600));
  notifWrite(NOTIF_LOG_KEY, log.slice(-40));
  if (!added.length) return 0;
  save();
  ui.selDate = added[0].date;
  if (ui.ym !== added[0].date.slice(0, 7)) ui.ym = added[0].date.slice(0, 7);
  render();
  const label = added.length === 1 ? `${added[0].memo} ${fmtWon(added[0].amount)}` : `${added.length}건`;
  toast(`알림에서 ${label} 자동 기록했어요`, () => {
    const ids = new Set(added.map(t => t.id));
    S.transactions = S.transactions.filter(t => !ids.has(t.id));
    save(); render(); toast('자동 기록을 취소했어요');
  });
  return added.length;
}

function notifPull() {
  if (!NATIVE) return 0;
  let raw = '[]';
  try { raw = NATIVE.takePending() || '[]'; } catch (e) { raw = '[]'; }
  return importNotifPayload(raw);
}

/* 앱(Java) 쪽에서 부르는 입구: 알림 전달 · 화면 복귀 · 뒤로가기 */
window.SalimBridge = {
  onPending(txt) { return importNotifPayload(txt); },
  onResume() {
    const on = notifEnabled();
    if (__notifWasOn === false && on) toast('알림 접근이 켜졌어요. 이제 결제 알림이 자동으로 기록돼요.');
    __notifWasOn = on;
    if (ui.view === 'settings') render();
    return notifPull();
  },
  back() {
    if ($('#modalRoot').innerHTML) { closeModal(); return 'modal'; }
    if (ui.view !== 'home') { ui.view = 'home'; render(); window.scrollTo({ top: 0 }); return 'view'; }
    return 'exit';
  }
};
