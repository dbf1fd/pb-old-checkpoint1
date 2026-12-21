'use strict';
// The ranks the game really has, numbered as the PC SEA 3.123 ladder: 0-51 (the cells of the game's rank icon sheet,
// interface_level_icon), 52-56 = the PC hero generals พลจัตวาอาวุโส .. ผู้บัญชาการสูงสุด (their looping badge, art.js) and
// 97-99 = มือใหม่ (bomb), GM, MOD (the sheet's cells 52-54). The server accepts more numbers (58-60, 101-112), but the game has
// no icon for them, so the panel does not offer them (game-server/src/gm/util.ts GAME_RANKS).
// Names: the game's Thai string table (STBL_IDX_RANK_<n>, art.js). A player who still holds another number shows "ยศ <n>" and
// a drawn badge.
(function (global) {
  const list = [];
  const add = (id, en, th, group, level = 0) => list.push({ id, en, th, group, level });
  const series = (start, count, en, th, group) => {
    for (let i = 0; i < count; i++) add(start + i, `${en} ${i + 1}`, `${th} ${i + 1}`, group, i + 1);
  };

  add(0, 'Trainee', 'ทหารฝึกหัด', 'recruit');
  add(1, 'Private', 'พลทหาร', 'enlisted');
  add(2, 'Private First Class', 'พลทหารชั้นหนึ่ง', 'enlisted');
  add(3, 'Corporal', 'สิบตรี', 'enlisted');
  add(4, 'Sergeant', 'สิบโท', 'enlisted');
  series(5, 3, 'Staff Sergeant', 'สิบเอก', 'nco');
  series(8, 4, 'Sergeant First Class', 'จ่าสิบตรี', 'nco');
  series(12, 5, 'Master Sergeant', 'จ่าสิบเอก', 'nco');
  series(17, 4, 'Second Lieutenant', 'ร้อยตรี', 'company');
  series(21, 5, 'First Lieutenant', 'ร้อยโท', 'company');
  series(26, 5, 'Captain', 'ร้อยเอก', 'company');
  series(31, 5, 'Major', 'พันตรี', 'field');
  series(36, 5, 'Lieutenant Colonel', 'พันโท', 'field');
  series(41, 5, 'Colonel', 'พันเอก', 'field');
  add(46, 'Brigadier General', 'พลจัตวา', 'general');
  add(47, 'Major General', 'พลตรี', 'general');
  add(48, 'Lieutenant General', 'พลโท', 'general');
  add(49, 'General', 'พลเอก', 'general');
  add(50, 'Commander', 'จอมพล', 'general');
  add(51, 'Hero', 'ฮีโร่', 'hero');
  add(52, 'Hero Brigadier General', 'พลจัตวาอาวุโส', 'senior');
  add(53, 'Hero Major General', 'พลตรีอาวุโส', 'senior');
  add(54, 'Hero Lieutenant General', 'พลโทอาวุโส', 'senior');
  add(55, 'Hero General', 'พลเอกอาวุโส', 'senior');
  add(56, 'Supreme Hero', 'ผู้บัญชาการสูงสุด', 'senior');
  add(97, 'Beginner', 'มือใหม่', 'special');
  add(98, 'Game Master', 'GM', 'staff');
  add(99, 'Moderator', 'MOD', 'staff');

  const byId = new Map(list.map(rank => [rank.id, rank]));
  /** the game's ranks: only these are offered anywhere in the panel */
  const isGameRank = id => byId.has(Number(id));

  const groups = [
    { key: 'recruit', title: 'ทหารใหม่และพลทหาร', members: ['recruit', 'enlisted'] },
    { key: 'nco', title: 'นายสิบ (Sergeant)', members: ['nco'] },
    { key: 'company', title: 'นายร้อย (Lieutenant / Captain)', members: ['company'] },
    { key: 'field', title: 'นายพัน (Major / Colonel)', members: ['field'] },
    { key: 'general', title: 'นายพลและฮีโร่', members: ['general', 'hero'] },
    { key: 'senior', title: 'นายพลอาวุโส (ยศจากเกม PC มีเอฟเฟกต์แสง)', members: ['senior'] },
    { key: 'staff', title: 'ยศพิเศษและทีมงาน (มือใหม่ / GM / MOD)', members: ['special', 'staff'] }
  ];

  const palette = {
    recruit: { plate: '#5d6672', edge: '#363d47', sym: '#e3e7ec' },
    enlisted: { plate: '#56713c', edge: '#2f421d', sym: '#f3ead0' },
    nco: { plate: '#7a5129', edge: '#462c13', sym: '#f6d57e' },
    company: { plate: '#31425f', edge: '#1a2539', sym: '#e4ebf5' },
    field: { plate: '#21386a', edge: '#0f1e40', sym: '#f4c44f' },
    general: { plate: '#9a2026', edge: '#560c10', sym: '#ffd54f', rim: '#f0bf3a' },
    hero: { plate: '#55308c', edge: '#2b134f', sym: '#ffd54f', rim: '#f0bf3a' },
    senior: { plate: '#3a2a1c', edge: '#1b120a', sym: '#ffd54f', rim: '#f0bf3a' },
    staff: { plate: '#2a2f38', edge: '#111419', sym: '#ffffff' },
    special: { plate: '#13756f', edge: '#073e3a', sym: '#d9fff8' }
  };

  const SHIELD = 'M32 3 L57 11.5 V31 C57 46.5 46.5 55.5 32 61 C17.5 55.5 7 46.5 7 31 V11.5 Z';
  const SHINE = 'M32 3 L7 11.5 V31 C7 46.5 17.5 55.5 32 61 Z';

  const f = n => Number(n.toFixed(2));
  const chevron = y => `<path d="M17 ${y + 8} L32 ${y} L47 ${y + 8} L47 ${y + 13} L32 ${y + 5} L17 ${y + 13} Z"/>`;
  const rocker = y => `<path d="M17 ${y} Q32 ${y + 8} 47 ${y} L47 ${y + 4.5} Q32 ${y + 12.5} 17 ${y + 4.5} Z"/>`;
  const bar = y => `<rect x="17" y="${y}" width="30" height="6.5" rx="1.6"/>`;
  const star = (cx, cy, r) => {
    const points = [];
    for (let i = 0; i < 10; i++) {
      const angle = -Math.PI / 2 + i * Math.PI / 5;
      const radius = i % 2 ? r * 0.42 : r;
      points.push(`${f(cx + radius * Math.cos(angle))},${f(cy + radius * Math.sin(angle))}`);
    }
    return `<polygon points="${points.join(' ')}"/>`;
  };
  const wreath = (color, y = 38) =>
    `<path d="M15 ${y - 6} Q19 ${y + 9} 32 ${y + 10} Q45 ${y + 9} 49 ${y - 6}" fill="none" stroke="${color}" stroke-width="2.6" stroke-linecap="round"/>` +
    [[17.5, y - 1], [21.5, y + 4.5], [26.5, y + 7.5], [37.5, y + 7.5], [42.5, y + 4.5], [46.5, y - 1]]
      .map(([x, yy]) => `<ellipse cx="${x}" cy="${yy}" rx="2.4" ry="1.4" transform="rotate(${x < 32 ? 40 : -40} ${x} ${yy})"/>`).join('');
  const pips = (count, color) => {
    let out = '';
    for (let i = 0; i < count; i++) out += `<circle cx="${f(32 + (i - (count - 1) / 2) * 5.4)}" cy="53.5" r="2.05" fill="${color}"/>`;
    return out;
  };
  const label = (text, size, color) =>
    `<text x="32" y="${size > 16 ? 39 : 37.5}" text-anchor="middle" font-family="'Segoe UI Black','Arial Black',Arial,sans-serif" font-weight="900" font-size="${size}" fill="${color}" letter-spacing="-.5">${text}</text>`;

  function body(rank, p) {
    const id = rank.id;
    switch (rank.group) {
      case 'recruit':
        return `<circle cx="32" cy="29" r="9.5" fill="none" stroke="${p.sym}" stroke-width="3.2"/><circle cx="32" cy="29" r="3.4"/>`;
      case 'enlisted':
        if (id === 1) return chevron(22);
        if (id === 2) return chevron(17) + rocker(33);
        if (id === 3) return chevron(18) + chevron(24);
        return chevron(14) + chevron(20) + chevron(26);
      case 'nco':
        if (id <= 7) return chevron(9) + chevron(15) + chevron(21) + rocker(37);
        if (id <= 11) return chevron(7) + chevron(13) + chevron(19) + rocker(34) + rocker(39.5);
        return chevron(7) + chevron(13) + chevron(19) + rocker(34) + rocker(39.5) + star(32, 29.5, 4.6);
      case 'company':
        if (id <= 20) return bar(24);
        if (id <= 25) return bar(18) + bar(30);
        return bar(13) + bar(24) + bar(35);
      case 'field': {
        const laurel = `<path d="M18 40 Q32 48 46 40" fill="none" stroke="${p.sym}" stroke-width="2.4" stroke-linecap="round"/>`;
        if (id <= 35) return star(32, 25, 11) + laurel;
        if (id <= 40) return star(23.5, 26, 7.6) + star(40.5, 26, 7.6) + laurel;
        return star(20.5, 28, 6.4) + star(32, 20.5, 6.4) + star(43.5, 28, 6.4) + laurel;
      }
      case 'general':
        if (id === 46) return star(32, 29, 12.5);
        if (id === 47) return star(23.5, 29, 8) + star(40.5, 29, 8);
        if (id === 48) return star(19.5, 30, 6.6) + star(32, 30, 6.6) + star(44.5, 30, 6.6);
        if (id === 49) return star(24, 21.5, 6.6) + star(40, 21.5, 6.6) + star(24, 36.5, 6.6) + star(40, 36.5, 6.6);
        return star(32, 15.5, 5.2) + star(21, 23.5, 5.2) + star(43, 23.5, 5.2) + star(25, 35, 5.2) + star(39, 35, 5.2) + wreath(p.sym, 40);
      case 'hero':
        return `<path d="M19 22 L23.5 12 L28 19 L32 9 L36 19 L40.5 12 L45 22 Z"/><rect x="19" y="23.5" width="26" height="3.2" rx="1"/>` +
          star(32, 36, 7.5) + wreath(p.sym, 40);
      case 'senior': {
        // the drawn stand-in until art.js has the game's badge: 1-5 stars (52-56)
        const n = id - 51, r = 6.4 - n * 0.5;
        let out = '';
        for (let i = 0; i < n; i++) out += star(32 + (i - (n - 1) / 2) * (r * 1.9), 29, r);
        return out;
      }
      case 'staff':
        if (id === 98) return label('GM', 21, '#fff');
        if (id === 99) return label('MOD', 15, '#fff');
        return label('STAFF', 11.5, '#fff') + `<text x="32" y="50" text-anchor="middle" font-family="Arial,sans-serif" font-weight="700" font-size="8" fill="#cfd6df">${id}</text>`;
      default:
        return `<path d="M32 13 L44 24 L32 43 L20 24 Z"/><path d="M20 24 H44 M26 24 L32 13 L38 24 L32 43 Z" fill="none" stroke="${p.plate}" stroke-width="1.4" stroke-linejoin="round"/>` +
          `<text x="32" y="53" text-anchor="middle" font-family="Arial,sans-serif" font-weight="700" font-size="8" fill="${p.sym}">${id}</text>`;
    }
  }

  function svg(id) {
    const rank = byId.get(Number(id)) || { id: Number(id), group: 'special', level: 0, en: `Rank ${id}` };
    let p = palette[rank.group];
    if (rank.group === 'staff') p = { ...p, plate: id === 98 ? '#c4262b' : id === 99 ? '#1f64c8' : '#2a2f38', edge: id === 98 ? '#6e0d10' : id === 99 ? '#0c3376' : '#111419' };
    const rim = p.rim ? `<path d="${SHIELD}" fill="none" stroke="${p.rim}" stroke-width="2.2" transform="translate(32 32) scale(.84) translate(-32 -32)"/>` : '';
    return `<svg viewBox="0 0 64 64" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">` +
      `<path d="${SHIELD}" fill="${p.plate}" stroke="${p.edge}" stroke-width="2.6" stroke-linejoin="round"/>` +
      `<path d="${SHINE}" fill="#ffffff" opacity=".08"/>${rim}` +
      `<g fill="${p.sym}">${body(rank, p)}</g>${pips(rank.level, p.sym)}</svg>`;
  }

  const local = id => (byId.get(Number(id)) || { th: `ยศ ${id}` }).th;
  const name = id => {
    if (!isGameRank(id)) return `ยศ ${id} (ไม่มีในเกม)`;
    return global.PBArt ? global.PBArt.rankName(Number(id), local(id)) : local(id);
  };
  const english = id => (byId.get(Number(id)) || { en: `Rank ${id}` }).en;

  /**
   * [RECRIADO] Rank table check for the page "ตารางยศ" (pages-game.js). The game promotes a player from rank r when his EXP
   * reaches "EXP สะสม + EXP เลื่อนยศ" of r's own row (game-server/src/shared/rankProgression.ts promotionsFor: ranks 0-50, and
   * only while EXP เลื่อนยศ is above 0). The next row's "EXP สะสม" only starts that rank's EXP bar. The table is connected when
   * both numbers are the same; a typing slip in one cell breaks that without any error.
   * rows: [{ id, total, next }] in any order. Returns the ranks 0-50 whose numbers do not meet, in rank order:
   *   { id, to, total, next, start, exit, fix }
   *   exit  = the EXP where the game really promotes (null when EXP เลื่อนยศ is 0: no promotion by EXP)
   *   start = EXP สะสม of the next rank's row
   *   fix   = the EXP เลื่อนยศ that moves the promotion to `start` (null when `start` is not above this row's EXP สะสม)
   */
  const chainGaps = rows => {
    const byRank = new Map();
    for (const row of rows) byRank.set(Number(row.id), row);
    const gaps = [];
    for (let id = 0; id <= 50; id++) {
      const row = byRank.get(id), up = byRank.get(id + 1);
      if (!row || !up) continue;
      const total = Number(row.total), next = Number(row.next), start = Number(up.total);
      if (!Number.isFinite(total) || !Number.isFinite(next) || !Number.isFinite(start)) continue;
      const exit = next > 0 ? total + next : null;
      if (exit === start) continue;
      gaps.push({ id, to: id + 1, total, next, start, exit, fix: start > total ? start - total : null });
    }
    return gaps;
  };

  global.PBRanks = { list, byId, groups, svg, name, english, isGameRank, chainGaps };
})(window);
