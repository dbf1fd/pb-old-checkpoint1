'use strict';
// Game art and Thai text for the GM panel, all from the pbx export (public/assets, served by the panel under /assets):
//  - item pictures: ui/cross/icons/index.json (item id -> sheet + rect, the same table the game's HUD uses)
//    and standalone portraits for custom avatars under ui/sea3123/icons/chars/
//  - rank icons: ui/cross/atlas/interface_level_icon.png, cell = rank, 24 px cells, 10 per row, 22 x 22 (ranks 0-51; 97-99 =
//    cells 52-54); the PC SEA 3.123 hero generals 52-56: ui/sea3123/rank/rank.json (their looping badge, as the game's heroRank.ts)
//  - map pictures: icons index "maps" (stage id, the first 35 maps match the server map id)
//  - Thai names: ui/locales/th.json (STBL_IDX_RANK_<n>, STBL_IDX_GAMEMODE_*)
(function (global) {
  const UI = '/assets/ui/';
  // REDLINE and REDLINE BLUE use the GM server's existing standalone portrait route.
  const CUSTOM_AVATAR_IDS = new Set([601905, 602906]);
  // [RECRIADO] (2026-11-14) the icon indexes are served max-age=3600: change this value whenever a custom item's picture changes
  const state = { icons: {}, goods: {}, maps: {}, atlases: {}, strings: null, heroRanks: null, loaded: false };

  const ready = Promise.all([
    fetch(UI + 'cross/icons/index.json?pbSeries=loikrathong1-icons-20261114c').then(r => (r.ok ? r.json() : null)).catch(() => null),
    fetch(UI + 'locales/th.json').then(r => (r.ok ? r.json() : null)).catch(() => null),
    fetch(UI + 'sea3123/rank/rank.json').then(r => (r.ok ? r.json() : null)).catch(() => null),
    fetch(UI + 'sea3123/namecard/index.json').then(r => (r.ok ? r.json() : null)).catch(() => null),
    fetch(UI + 'sea3123/icons/index.json?pbSeries=loikrathong1-icons-20261114c').then(r => (r.ok ? r.json() : null)).catch(() => null)
  ]).then(([index, strings, heroRanks, nameCards, pcIcons]) => {
    state.nameCards = (nameCards && nameCards.cards) || {};
    state.pcIcons = (pcIcons && pcIcons.icons) || {};
    if (index) {
      state.icons = index.icons || {};
      state.goods = index.goods || {};
      state.maps = index.maps || {};
      state.atlases = index.atlases || {};
    }
    state.strings = strings;
    state.heroRanks = heroRanks;
    state.loaded = true;
  });

  const clean = s => String(s || '').replace(/\{[^}]*\}/g, '').replace(/\s+/g, ' ').trim();
  const text = (key, fallback) => {
    const v = state.strings && state.strings[key];
    return (v && clean(v)) || fallback;
  };

  /** the icon entry of an item id, the same lookup as the game (src/lobby/screens/icons.ts iconOf: icons, then goods, coupon
   *  17 DD GGG -> its function item 16 00 GGG), plus good ids (item id * 100 + variant code) -> their item */
  function entry(id) {
    const n = Number(id);
    if (!n) return null;
    if (CUSTOM_AVATAR_IDS.has(n)) return { sheet: `sea3123/icons/chars/${n}.png`, x: 0, y: 0, w: 134, h: 78, sheetW: 134, sheetH: 78 };
    // a PC name card (class 34 / 35): frame 0 of its strip (ui/sea3123/namecard, as the game's nameCard.ts nameCardIcon)
    const card = (Math.floor(n / 100000) === 34 || Math.floor(n / 100000) === 35) && state.nameCards && state.nameCards[String(n)];
    if (card) return card.icon ? { sheet: 'sea3123/namecard/' + card.icon, x: 0, y: 0, w: card.w, h: card.h, sheetW: card.w, sheetH: card.h }
      : { sheet: 'sea3123/namecard/' + card.png, x: 0, y: 0, w: card.w, h: card.h, sheetW: card.w, sheetH: card.h * card.frames.length };
    let e = state.icons[String(n)] || state.goods[String(n)];
    if (!e && Math.floor(n / 100000) === 17) e = state.icons[String(1600000 + (n % 1000))];
    if (!e && n >= 10000000) return entry(Math.floor(n / 100));
    // a PC shop item the Cross index lacks: its PC picture (ui/sea3123/icons, as the game's pcItemIcons.ts)
    const pc = !e && state.pcIcons && state.pcIcons[String(n)];
    if (pc) return { sheet: 'sea3123/icons/' + pc.png, x: 0, y: 0, w: pc.w, h: pc.h, sheetW: pc.w, sheetH: pc.h };
    return e && e.sheet ? e : null;
  }

  let cellId = 0;
  /** [RECRIADO] Clip the atlas to the exact exported cell before fitting it, like
   * src/lobby/screens/icons.ts paintRect. Item IDs, source pixels and proportions stay the same.
   * A viewBox alone also paints neighbouring cells into the letterbox area of a differently shaped box. */
  const cell = (href, sheetW, sheetH, x, y, w, h) => {
    const clip = `pb-art-cell-${++cellId}`;
    return `<svg class="sprite" viewBox="0 0 ${w} ${h}" preserveAspectRatio="xMidYMid meet" aria-hidden="true"><defs><clipPath id="${clip}" clipPathUnits="userSpaceOnUse"><rect width="${w}" height="${h}"/></clipPath></defs><g clip-path="url(#${clip})"><image href="${href}" x="${-x}" y="${-y}" width="${sheetW}" height="${sheetH}"/></g></svg>`;
  };

  /** the game's picture of an item (or good) id; '' when the game has none */
  function item(id) {
    const e = entry(id);
    if (!e) return '';
    // a PC gun's picture is a PNG of its own (no atlas): the cell is the whole image
    const atlas = e.sheetH ? { w: e.sheetW, h: e.sheetH } : state.atlases[e.atlas] || (e.atlas ? { w: 1024, h: 1024 } : { w: e.x + e.w, h: e.y + e.h });
    return cell(UI + e.sheet, atlas.w, atlas.h, e.x, e.y, e.w, e.h);
  }
  const hasItem = id => !!entry(id);

  function map(mapId) {
    const e = Number(mapId) >= 1 && Number(mapId) <= 35 ? state.maps[String(mapId)] : null;
    if (!e || !e.sheet) return '';
    const atlas = state.atlases[e.atlas] || { w: 1024, h: 1024 };
    return cell(UI + e.sheet, atlas.w, atlas.h, e.x, e.y, e.w, e.h);
  }

  /** keyframes of a hero rank strip (background-position percentages: the same at any box size), added once */
  const heroKeys = new Set();
  function heroKeyframes(n, size, sheet, frames) {
    const name = `pbHeroRank${n}${size[0]}`, total = frames.reduce((t, f) => t + f.ms, 0);
    const pct = (v, w) => `${+((v / (w - sheet.cell)) * 100).toFixed(4)}%`;
    if (!heroKeys.has(name)) {
      heroKeys.add(name);
      let t = 0, body = '';
      for (const f of frames) { body += `${+((t / total) * 100).toFixed(4)}%{background-position:${pct(f.x, sheet.w)} ${pct(f.y, sheet.h)}}`; t += f.ms; }
      const st = document.getElementById('pb-hero-rank') || document.head.appendChild(Object.assign(document.createElement('style'), { id: 'pb-hero-rank' }));
      st.appendChild(document.createTextNode(`@keyframes ${name}{${body}}`));
    }
    return { name, total, pos: `${pct(frames[0].x, sheet.w)} ${pct(frames[0].y, sheet.h)}` };
  }

  /** PC rank -> Cross interface_level_icon cell (97 beginner, 98 GM, 99 MOD = cells 52-54) */
  const RANK_CELL = { 97: 52, 98: 53, 99: 54 };

  /** rank icon ('' when the game has none): the Cross cell, or the looping badge of a PC hero general (52-56); px = box size */
  function rank(id, px = 32) {
    const n = Number(id);
    const hero = state.heroRanks && state.heroRanks.ranks[n];
    if (hero) {
      const size = px * (window.devicePixelRatio || 1) > 32 ? 'large' : 'small', sheet = state.heroRanks.sheets[size];
      const k = heroKeyframes(n, size, sheet, hero[size].frames);
      return `<span class="sprite hero-rank" style="display:block;width:100%;height:100%;background:url(${UI}sea3123/rank/${sheet.png}) no-repeat ${k.pos} / ${+((sheet.w / sheet.cell) * 100).toFixed(4)}% ${+((sheet.h / sheet.cell) * 100).toFixed(4)}%;animation:${k.name} ${k.total}ms step-end infinite"></span>`;
    }
    const c = RANK_CELL[n] ?? n;
    if (!(Number.isInteger(c) && c >= 0 && c <= 54 && (c <= 51 || RANK_CELL[n] !== undefined))) return '';
    return cell(UI + 'cross/atlas/interface_level_icon.png', 256, 256, (c % 10) * 24 + 1, Math.floor(c / 10) * 24 + 1, 22, 22);
  }

  const rankName = (id, fallback) => text(`STBL_IDX_RANK_${id}`, fallback || `ยศ ${id}`);

  const MODE_KEYS = {
    DeathMatch: 'STBL_IDX_GAMEMODE_DEATHMATCH', Bomb: 'STBL_IDX_GAMEMODE_BOMB', Destroy: 'STBL_IDX_GAMEMODE_DESTROY',
    Annihilation: 'STBL_IDX_GAMEMODE_ANNIHILATION', Defense: 'STBL_IDX_GAMEMODE_DEFENCE', Boss: 'STBL_IDX_GAMEMODE_BOSS',
    Ace: 'STBL_IDX_GAMEMODE_ACE', BattleRoyale: 'STBL_IDX_GAMEMODE_BATTLEROYAL', Tutorial: 'STBL_IDX_GAMEMODE_TUTORIAL',
    CrossCounter: 'STBL_IDX_GAMEMODE_CROSSCOUNT', Convoy: 'STBL_IDX_GAMEMODE_CONVOY', Runaway: 'STBL_IDX_GAMEMODE_RUNAWAY'
  };
  const MODE_TH = {
    DeathMatch: 'เดธแมตช์', Bomb: 'วางระเบิด', Destroy: 'ทำลายเป้าหมาย', Annihilation: 'กวาดล้าง', Defense: 'ป้องกัน', Boss: 'บอส',
    Ace: 'เอซ', BattleRoyale: 'แบทเทิลรอยัล', Tutorial: 'ฝึกซ้อม', CrossCounter: 'ครอสเคาน์เตอร์', Convoy: 'คุ้มกัน', Runaway: 'หลบหนี',
    FreeForAll: 'ตัวใครตัวมัน', StepUp: 'สเต็ปอัพ', Domination: 'ยึดพื้นที่', Seize: 'ยึดธง', Glass: 'กระจก'
  };
  const modeName = key => text(MODE_KEYS[key], MODE_TH[key] || key);

  global.PBArt = { ready, item, hasItem, map, rank, rankName, modeName, text, state };
})(window);
