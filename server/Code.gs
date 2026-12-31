/**
 * Серверная часть графика ПВЗ (Google Apps Script).
 * Таблица — единая база:
 *   лист shifts:  date | objectId | employee | note | updatedBy  (employee пустой = свободный слот)
 *   лист objects: id | title
 * PIN администратора хранится в Script Properties под ключом ADMIN_PIN, в коде его нет.
 */

const EMPLOYEES = ['Денис Ш', 'Людмила И', 'Денис В', 'Александра Ш'];
const SHIFTS = 'shifts';
const OBJECTS = 'objects';
const TZ = 'Asia/Yekaterinburg';

function doGet(e) {
  const action = (e.parameter.action || 'state');
  if (action === 'state') {
    return json({ ok: true, shifts: readSheet(SHIFTS), objects: readSheet(OBJECTS) });
  }
  return json({ ok: false, error: 'unknown action' });
}

function doPost(e) {
  const body = JSON.parse(e.postData.contents);
  const admin = isAdmin(body.pin);
  if (body.action === 'login') return json({ ok: admin });

  const lock = LockService.getScriptLock();
  lock.waitLock(15000);
  try {
    if (body.action === 'setShift') return json(setShift(body, admin));
    if (body.action === 'swap') return json(swap(body, admin));
    if (body.action === 'addObject') return json(addObject(body, admin));
    return json({ ok: false, error: 'unknown action' });
  } finally {
    lock.releaseLock();
  }
}

function isAdmin(pin) {
  return !!pin && pin === PropertiesService.getScriptProperties().getProperty('ADMIN_PIN');
}

/** Поставить сотрудника на слот или освободить его (employee пустой). */
function setShift(b, admin) {
  const sh = sheet(SHIFTS);
  const row = findRow(sh, b.date, b.objectId);
  if (row < 0) return { ok: false, error: 'слот не найден' };
  const cur = sh.getRange(row, 3).getValue();
  const next = b.employee || '';
  if (!admin) {
    if (!EMPLOYEES.includes(b.actor)) return { ok: false, error: 'неизвестный сотрудник' };
    if (cur && cur !== b.actor) return { ok: false, error: 'слот занят другим сотрудником' };
    if (next && next !== b.actor) return { ok: false, error: 'можно ставить только себя' };
  }
  const note = b.note !== undefined ? b.note : sh.getRange(row, 4).getValue();
  sh.getRange(row, 3, 1, 3).setValues([[next, note, admin ? 'admin' : b.actor]]);
  return { ok: true };
}

/** Обмен сменами. Меняться может тот, чья смена участвует в обмене (в том числе со свободным слотом). */
function swap(b, admin) {
  const sh = sheet(SHIFTS);
  const ra = findRow(sh, b.a.date, b.a.objectId);
  const rb = findRow(sh, b.b.date, b.b.objectId);
  if (ra < 0 || rb < 0) return { ok: false, error: 'слот не найден' };
  const ea = sh.getRange(ra, 3).getValue();
  const eb = sh.getRange(rb, 3).getValue();
  if (!admin) {
    if (!EMPLOYEES.includes(b.actor)) return { ok: false, error: 'неизвестный сотрудник' };
    if (ea !== b.actor && eb !== b.actor) return { ok: false, error: 'меняться можно только своей сменой' };
  }
  const by = admin ? 'admin' : b.actor;
  sh.getRange(ra, 3).setValue(eb);
  sh.getRange(rb, 3).setValue(ea);
  sh.getRange(ra, 5).setValue(by);
  sh.getRange(rb, 5).setValue(by);
  return { ok: true };
}

function addObject(b, admin) {
  if (!admin) return { ok: false, error: 'только для администратора' };
  const id = 'o' + Date.now();
  sheet(OBJECTS).appendRow([id, String(b.title).trim()]);
  return { ok: true, id: id };
}

/** Запускается один раз вручную: заполняет листы базовыми сменами с 01.11.2026 по 31.01.2027. */
function seed() {
  const shifts = sheet(SHIFTS);
  if (shifts.getLastRow() > 1) throw new Error('Данные уже есть. Очистите лист shifts, чтобы пересоздать.');
  shifts.getRange('A:A').setNumberFormat('@');
  shifts.getRange(1, 1, 1, 5).setValues([['date', 'objectId', 'employee', 'note', 'updatedBy']]);

  const exceptions = {
    '2026-11-04|azi': ['Денис В', 'замена'],
    '2026-11-05|azi': ['Денис В', 'вторую половину дня выходил Александра Ш'],
    '2026-11-08|azi': ['Денис В', 'замена']
  };

  const anchor = Date.UTC(2026, 11, 30);
  const day = 86400000;
  const out = [];
  for (let t = Date.UTC(2026, 10, 1); t <= Date.UTC(2027, 0, 31); t += day) {
    const ds = new Date(t).toISOString().slice(0, 10);
    const block = Math.floor((t - anchor) / day / 2);
    const beb = (((block % 2) + 2) % 2 === 0) ? 'Людмила И' : 'Денис Ш';
    const dow = new Date(t).getUTCDay(); // 0 — вс, 3 — ср
    const azi = (dow === 0 || dow === 3) ? 'Александра Ш' : 'Денис В';
    out.push([ds, 'beb', beb, '', 'seed']);
    const ex = exceptions[ds + '|azi'];
    out.push(ex ? [ds, 'azi', ex[0], ex[1], 'seed'] : [ds, 'azi', azi, '', 'seed']);
  }
  shifts.getRange(2, 1, out.length, 5).setValues(out);

  const objects = sheet(OBJECTS);
  if (objects.getLastRow() < 2) {
    objects.getRange(1, 1, 3, 2).setValues([['id', 'title'], ['beb', 'Бебеля 136'], ['azi', 'Азина 55']]);
  }
}

/** Дописывает базовые смены на февраль и март 2027 по тем же правилам. Существующие строки не трогает. */
function extend() {
  const sh = sheet(SHIFTS);
  const existing = new Set(readSheet(SHIFTS).map(r => r.date + '|' + r.objectId));
  const anchor = Date.UTC(2026, 11, 30);
  const day = 86400000;
  const out = [];
  for (let t = Date.UTC(2027, 1, 1); t <= Date.UTC(2027, 2, 31); t += day) {
    const ds = new Date(t).toISOString().slice(0, 10);
    const block = Math.floor((t - anchor) / day / 2);
    const beb = (((block % 2) + 2) % 2 === 0) ? 'Людмила И' : 'Денис Ш';
    const dow = new Date(t).getUTCDay(); // 0 — вс, 3 — ср
    const azi = (dow === 0 || dow === 3) ? 'Александра Ш' : 'Денис В';
    if (!existing.has(ds + '|beb')) out.push([ds, 'beb', beb, '', 'extend']);
    if (!existing.has(ds + '|azi')) out.push([ds, 'azi', azi, '', 'extend']);
  }
  if (out.length) sh.getRange(sh.getLastRow() + 1, 1, out.length, 5).setValues(out);
  return out.length;
}

function findRow(sh, date, objectId) {
  const data = sh.getDataRange().getValues();
  for (let i = 1; i < data.length; i++) {
    if (cellText(data[i][0]) === date && String(data[i][1]) === objectId) return i + 1;
  }
  return -1;
}

function readSheet(name) {
  const data = sheet(name).getDataRange().getValues();
  const head = data.shift();
  return data
    .filter(r => r[0] !== '')
    .map(r => Object.fromEntries(head.map((h, i) => [h, cellText(r[i])])));
}

function cellText(v) {
  if (v instanceof Date) return Utilities.formatDate(v, TZ, 'yyyy-MM-dd');
  return String(v);
}

function sheet(name) {
  const s = SpreadsheetApp.getActive().getSheetByName(name);
  if (!s) throw new Error('нет листа ' + name);
  return s;
}

function json(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj)).setMimeType(ContentService.MimeType.JSON);
}
