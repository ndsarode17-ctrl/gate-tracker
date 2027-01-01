/* ---------------- SCIENTIFIC CALCULATOR + MATHS SOLVER (all on the phone, no AI, no internet) ----------------
   CX = engine: parse text -> tree -> number / derivative / polynomial / equations / matrix.
   mathAnswer(text) answers a typed maths question, or '' if it does not understand all of it.
   calcSheet() is the calculator screen. Never uses eval(). */
const CX = (() => {
  const E = m => { throw new Error(m); };
  const FN1 = 'asinh acosh atanh sinh cosh tanh asin acos atan acot asec acosec cosec csc sec cot sin cos tan sqrt cbrt ln log2 log exp abs'.split(' ');
  const SUP = { '⁰':0,'¹':1,'²':2,'³':3,'⁴':4,'⁵':5,'⁶':6,'⁷':7,'⁸':8,'⁹':9 };
  function clean(s) {
    s = s.replace(/[−–—]/g, '-').replace(/[×·∙*]/g, '*').replace(/÷/g, '/').replace(/\*\*/g, '^').replace(/,(?=\d\d\d(\D|$))(?<=\d,)/g, m => m).replace(/[[{]/g, '(').replace(/[\]}]/g, ')')
      .replace(/(sinh|cosh|tanh|sin|cos|tan|cot|sec|cosec)\s*(⁻¹|\^\s*\(?\s*-1\s*\)?)/gi, 'a$1').replace(/arc\s*(sin|cos|tan|cot|sec|cosec)/gi, 'a$1')
      .replace(/⁻([⁰¹²³⁴⁵⁶⁷⁸⁹]+)/g, (_, d) => '^(-' + [...d].map(x => SUP[x]).join('') + ')').replace(/[⁰¹²³⁴⁵⁶⁷⁸⁹]+/g, d => '^' + [...d].map(x => SUP[x]).join(''))
      .replace(/√/g, 'sqrt ').replace(/∛/g, 'cbrt ').replace(/½/g, '(1/2)').replace(/¼/g, '(1/4)').replace(/¾/g, '(3/4)').replace(/π/g, ' pi ').replace(/\bcosec\b/gi, 'cosec');
    return s;
  }
  function lex(s, vars) {
    s = clean(s); const out = []; let i = 0;
    while (i < s.length) {
      const r = s.slice(i); let m;
      if (m = r.match(/^\s+/)) { i += m[0].length; continue; }
      if (m = r.match(/^(\d+(?:\.\d*)?|\.\d+)(?:E([+-]?\d+))?/)) { out.push({ k:'n', v: parseFloat(m[1] + (m[2] ? 'e' + m[2] : '')) }); i += m[0].length; continue; }
      if (m = r.match(/^[a-zA-Z]+\d?/)) {
        let w = m[0]; const low = w.toLowerCase();
        const f = low === 'log2' ? 'log2' : FN1.find(f => low.startsWith(f)) ;
        if (/^ans/i.test(w)) { out.push({ k:'v', n:'Ans' }); i += 3; continue; }
        if (/^ncr|^npr/i.test(w)) { out.push({ k:'f', n: low.slice(0, 3) }); i += 3; continue; }
        if (/^(logb|root|max|min|gcd|lcm)/.test(low)) { const g = low.match(/^(logb|root|max|min|gcd|lcm)/)[0]; out.push({ k:'f', n:g }); i += g.length; continue; }
        if (f) { out.push({ k:'f', n: f === 'csc' ? 'cosec' : f }); i += f.length; continue; }
        if (low.startsWith('pi')) { out.push({ k:'v', n:'π' }); i += 2; continue; }
        const c = w[0], prev = out[out.length-1], nx = s.slice(i + 1).match(/^\s*(\d)/);
        if ((c === 'C' || c === 'P') && prev && (prev.k === 'n' || prev.o === ')') && nx) { out.push({ k:'o', o: c === 'C' ? 'nCr' : 'nPr' }); i++; continue; }
        if (c === 'e') out.push({ k:'v', n:'e' }); else if (vars && vars.includes(c)) out.push({ k:'v', n:c }); else E('I don\'t know "' + w + '"');
        i++; continue;
      }
      if ('+-*/^!%(),°'.includes(r[0])) { if (r[0] === '°') { i++; out.push({ k:'deg' }); continue; } out.push({ k:'o', o:r[0] }); i++; continue; }
      E('I don\'t know "' + r[0] + '"');
    }
    return out;
  }
  // loose: 1/2x means (1/2)x (typed maths); otherwise 1/2π means 1/(2π), like a Casio
  function parse(s, vars, loose) {
    const t = lex(s, vars); let p = 0;
    const is = o => t[p] && t[p].k === 'o' && t[p].o === o, op = (o, a, b) => ({ t:'op', o, a, b });
    const starts = () => t[p] && (t[p].k === 'n' || t[p].k === 'v' || t[p].k === 'f' || is('('));
    function sum() { let a = is('-') || is('+') ? null : prod(); if (!a) { const neg = is('-'); p++; a = prod(); if (neg) a = { t:'neg', a }; }
      while (is('+') || is('-')) { const o = t[p++].o, b = prod(); a = op(o, a, b); } return a; }
    function prod() { let a = imp();
      for (;;) { if (is('*') || is('/')) { const o = t[p++].o; a = op(o, a, imp()); } else if (is('nCr') || is('nPr')) { const n = t[p++].o.toLowerCase(); a = { t:'f', n, a:[a, imp()] }; } else if (loose && starts()) a = op('*', a, unary()); else return a; } }
    function imp() { let a = unary(); while (!loose && starts()) a = op('*', a, unary()); return a; }
    function unary() { if (is('-')) { p++; return { t:'neg', a:unary() }; } if (is('+')) { p++; return unary(); } return pow(); }
    function pow() { const a = post(); if (is('^')) { p++; return op('^', a, unary()); } return a; }
    function post() { let a = atom(); for (;;) { if (is('!')) { p++; a = { t:'f', n:'fact', a:[a] }; } else if (is('%')) { p++; a = { t:'pct', a }; } else if (t[p] && t[p].k === 'deg') { p++; a = { t:'deg', a }; } else return a; } }
    function atom() {
      const x = t[p]; if (!x) E('The sum is not finished');
      if (x.k === 'n') { p++; return { t:'n', v:x.v }; } if (x.k === 'v') { p++; return { t:'v', n:x.n }; }
      if (is('(')) { p++; const a = sum(); if (is(')')) p++; else if (p < t.length) E('A bracket is missing'); return a; }
      if (x.k === 'f') { p++; let pw = null;
        if (is('^')) { p++; pw = atom(); }                       // sin²30
        if (is('(')) { p++; const a = [sum()]; while (is(',')) { p++; a.push(sum()); } if (is(')')) p++; else if (p < t.length) E('A bracket is missing'); return wrap(x.n, a, pw); }
        let a = is('-') ? unary() : pow(); while (starts() && t[p].k === 'v') a = op('*', a, pow());   // sin 2x
        return wrap(x.n, [a], pw); }
      E('Something is missing before "' + (x.o || '') + '"');
    }
    const wrap = (n, a, pw) => { const two = { logb:1, root:1, ncr:1, npr:1, gcd:1, lcm:1 };
      if (two[n] && a.length !== 2) E(n + ' needs two values'); if (n === 'log' && a.length === 2) n = 'logb', a = [a[1], a[0]]; else if (!two[n] && !/^(max|min)$/.test(n) && a.length !== 1) E(n + ' takes one value');
      const f = { t:'f', n, a }; return pw ? op('^', f, pw) : f; };
    if (!t.length) E('Type something'); const r = sum(); if (p < t.length) E('I don\'t understand the part after that'); return r;
  }
  const near = (x, e) => Math.abs(x - Math.round(x)) < (e || 1e-9);
  const tidy = x => { const r = Math.round(x * 1e14) / 1e14; return Math.abs(x) < 10 && Math.abs(x - r) < 4e-15 ? r : x; };
  function ev(n, env) {
    env = env || {}; const k = env.deg ? Math.PI / 180 : 1, go = x => ev(x, env);
    switch (n.t) {
      case 'n': return n.v;
      case 'v': if (n.n === 'π') return Math.PI; if (n.n === 'e') return Math.E; if (n.n in env) return env[n.n]; return E('No value for ' + n.n);
      case 'neg': return -go(n.a); case 'pct': return go(n.a) / 100; case 'deg': return env.deg ? go(n.a) : go(n.a) * Math.PI / 180;
      case 'op': { const a = go(n.a), b = n.b.t === 'pct' && (n.o === '+' || n.o === '-') ? a * go(n.b) : go(n.b);
        if (n.o === '+') return a + b; if (n.o === '-') return a - b; if (n.o === '*') return a * b;
        if (n.o === '/') return b === 0 ? E('Can\'t divide by 0') : a / b;
        if (a === 0 && b < 0) E('Can\'t divide by 0');
        if (a < 0 && !near(b, 1e-12)) { const q = 1 / b; if (near(q) && Math.abs(Math.round(q)) % 2) return -Math.pow(-a, b); E('Not a real number'); } return Math.pow(a, b); }
      case 'f': { const v = n.a.map(go), x = v[0];
        const trig = (f) => tidy(f(x * k)), inv = f => { const r = f(x); return isNaN(r) ? E('Not possible: the value must be between -1 and 1') : tidy(r / k); };
        const pos = (f) => x <= 0 ? E('Log needs a number above 0') : f(x), rc = f => { const d = tidy(f(x * k)); return d === 0 ? E('Not defined at this angle') : 1 / d; };
        switch (n.n) {
          case 'sin': return trig(Math.sin); case 'cos': return trig(Math.cos);
          case 'tan': return tidy(Math.cos(x * k)) === 0 ? E('tan is not defined at this angle') : tidy(Math.tan(x * k));
          case 'cosec': return rc(Math.sin); case 'sec': return rc(Math.cos); case 'cot': { const s = tidy(Math.sin(x * k)); return s === 0 ? E('Not defined at this angle') : tidy(Math.cos(x * k)) / s; }
          case 'asin': return inv(Math.asin); case 'acos': return inv(Math.acos); case 'atan': return Math.atan(x) / k; case 'acot': return (Math.PI / 2 - Math.atan(x)) / k;
          case 'asec': return Math.abs(x) < 1 ? E('Not possible') : Math.acos(1 / x) / k; case 'acosec': return Math.abs(x) < 1 ? E('Not possible') : Math.asin(1 / x) / k;
          case 'sinh': case 'cosh': case 'tanh': case 'asinh': case 'cbrt': case 'exp': case 'abs': return Math[n.n](x);
          case 'acosh': return x < 1 ? E('Not possible') : Math.acosh(x); case 'atanh': return Math.abs(x) >= 1 ? E('Not possible') : Math.atanh(x);
          case 'sqrt': return x < 0 ? E('Root of a negative number') : Math.sqrt(x); case 'ln': return pos(Math.log); case 'log': return pos(Math.log10); case 'log2': return pos(Math.log2);
          case 'logb': return v[1] <= 0 || x <= 0 || x === 1 ? E('Log needs numbers above 0') : tidy(Math.log(v[1]) / Math.log(x));
          case 'root': return x === 0 ? E('Not possible') : v[1] < 0 ? (near(x) && Math.abs(Math.round(x)) % 2 ? -Math.pow(-v[1], 1 / x) : E('Not a real number')) : Math.pow(v[1], 1 / x);
          case 'fact': { if (!near(x) || x < 0) E('! needs a whole number'); if (x > 170) E('Too big'); let r = 1; for (let i = 2; i <= Math.round(x); i++) r *= i; return r; }
          case 'ncr': case 'npr': { const [N, R] = v.map(Math.round); if (!near(v[0]) || !near(v[1]) || R < 0 || N < R) E('n must be a whole number, not less than r'); let r = 1; for (let i = 0; i < R; i++) r = n.n === 'npr' ? r * (N - i) : r * (N - i) / (i + 1); return n.n === 'ncr' ? Math.round(r) : r; }
          case 'max': return Math.max(...v); case 'min': return Math.min(...v);
          case 'gcd': case 'lcm': { const g = (a, b) => b ? g(b, a % b) : a; if (!v.every(y => near(y) && y > 0)) E('Needs whole numbers'); const q = g(Math.round(x), Math.round(v[1])); return n.n === 'gcd' ? q : x * v[1] / q; }
        } }
    }
    return E('Not supported');
  }
  const SUPS = '⁰¹²³⁴⁵⁶⁷⁸⁹', sup = n => String(n).replace('-', '⁻').replace(/\d/g, d => SUPS[d]);
  function fmt(x, dig) {
    if (!isFinite(x)) return isNaN(x) ? 'Not a number' : 'Too big'; if (x === 0) return '0';
    dig = dig || 10; const a = Math.abs(x); if (a < 1e-13 && dig >= 10 && a > 0 && a < 1e-300) return '0';
    if (a >= 1e12 || a < 1e-4) { const [m, e] = x.toExponential(dig - 1).split('e'); return String(+m) + '×10' + sup(+e); }
    return String(+x.toPrecision(dig));
  }
  function frac(x, maxD) { maxD = maxD || 1000; if (!isFinite(x) || near(x, 1e-12) || Math.abs(x) > 1e6) return null; let a = Math.abs(x), h0 = 0, h1 = 1, k0 = 1, k1 = 0, r = a;
    for (let i = 0; i < 20; i++) { const q = Math.floor(r); [h0, h1] = [h1, q * h1 + h0]; [k0, k1] = [k1, q * k1 + k0]; if (k1 > maxD) return null; if (Math.abs(h1 / k1 - a) < 1e-11 * Math.max(1, a)) return [x < 0 ? -h1 : h1, k1]; r = 1 / (r - q); } return null; }
  function exact(x) { const f = frac(x); if (f) return f[0] + '/' + f[1];
    for (const [c, s] of [[Math.PI, 'π']]) { const r = x / c, g = near(r, 1e-11) ? [Math.round(r), 1] : frac(r, 360); if (g && g[0]) return (g[0] === 1 ? '' : g[0] === -1 ? '-' : g[0]) + s + (g[1] === 1 ? '' : '/' + g[1]); }
    const sq = x * x, g = near(sq, 1e-10) ? [Math.round(sq), 1] : frac(sq, 400); if (g && g[0] > 0 && g[0] * g[1] < 1e5) { let n = g[0] * g[1], o = 1; for (let i = Math.floor(Math.sqrt(n)); i > 1; i--) if (n % (i * i) === 0) { o = i; n /= i * i; break; } let d = g[1]; const gc = (a, b) => b ? gc(b, a % b) : a, c = gc(o, d); o /= c; d /= c;
      if (n > 1) return (x < 0 ? '-' : '') + (o > 1 ? o : '') + '√' + n + (d > 1 ? '/' + d : ''); } return ''; }
  /* ---- algebra ---- */
  const N = v => ({ t:'n', v }), isN = (n, v) => n.t === 'n' && (v === undefined || n.v === v), O = (o, a, b) => simp1({ t:'op', o, a, b }), F = (n, a) => ({ t:'f', n, a:[a] }), has = (n, x) => n.t === 'v' ? n.n === x : n.t === 'n' ? false : n.t === 'op' ? has(n.a, x) || has(n.b, x) : n.t === 'f' ? n.a.some(y => has(y, x)) : has(n.a, x);
  const neg = a => a.t === 'neg' ? a.a : isN(a) ? N(-a.v) : { t:'neg', a };
  function simp1(n) {
    if (n.t !== 'op') return n; const { o, a, b } = n;
    if (isN(a) && isN(b)) { if (o === '+') return N(a.v + b.v); if (o === '-') return N(a.v - b.v); if (o === '*') return N(a.v * b.v); if (o === '/' && b.v && near(a.v / b.v)) return N(a.v / b.v); if (o === '^' && near(b.v) && b.v >= 0 && Math.abs(a.v) < 1e4 && b.v < 6) return N(Math.pow(a.v, b.v)); }
    if (o === '+') { if (isN(a, 0)) return b; if (isN(b, 0)) return a; if (b.t === 'neg') return O('-', a, b.a); if (isN(b) && b.v < 0) return O('-', a, N(-b.v)); if (str(a) === str(b)) return O('*', N(2), a); }
    if (o === '-') { if (isN(b, 0)) return a; if (isN(a, 0)) return neg(b); if (b.t === 'neg') return O('+', a, b.a); if (isN(b) && b.v < 0) return O('+', a, N(-b.v)); if (str(a) === str(b)) return N(0); }
    if (o === '*') { if (isN(a, 0) || isN(b, 0)) return N(0); if (isN(a, 1)) return b; if (isN(b, 1)) return a; if (isN(a, -1)) return neg(b); if (isN(b)) return O('*', b, a); if (a.t === 'neg') return neg(O('*', a.a, b)); if (b.t === 'neg') return neg(O('*', a, b.a));
      if (isN(a) && b.t === 'op' && b.o === '*' && isN(b.a)) return O('*', N(a.v * b.a.v), b.b); if (b.t === 'op' && b.o === '*' && isN(b.a)) return O('*', b.a, O('*', a, b.b)); if (a.t === 'op' && a.o === '*' && isN(a.a)) return O('*', a.a, O('*', a.b, b));
      if (b.t === 'op' && b.o === '/') return O('/', O('*', a, b.a), b.b); if (a.t === 'op' && a.o === '/') return O('/', O('*', a.a, b), a.b);
      const base = x => x.t === 'op' && x.o === '^' && isN(x.b) ? [x.a, x.b.v] : [x, 1], [p, i] = base(a), [q, j] = base(b); if (!isN(p) && str(p) === str(q)) return O('^', p, N(i + j)); }
    if (o === '/') { if (isN(a, 0)) return N(0); if (isN(b, 1)) return a; if (a.t === 'neg') return neg(O('/', a.a, b)); if (str(a) === str(b)) return N(1); if (isN(b) && a.t === 'op' && a.o === '*' && isN(a.a) && near(a.a.v / b.v)) return O('*', N(a.a.v / b.v), a.b);
      if (a.t === 'op' && a.o === '/') return O('/', a.a, O('*', a.b, b)); }
    if (o === '^') { if (isN(b, 0)) return N(1); if (isN(b, 1)) return a; if (a.t === 'op' && a.o === '^' && isN(a.b) && isN(b) && near(b.v)) return O('^', a.a, N(a.b.v * b.v)); }
    return n;
  }
  function simp(n) { if (n.t === 'op') return simp1({ t:'op', o:n.o, a:simp(n.a), b:simp(n.b) }); if (n.t === 'neg') return neg(simp(n.a)); if (n.t === 'f') return { t:'f', n:n.n, a:n.a.map(simp) }; return n; }
  const D = { sin:u => F('cos', u), cos:u => neg(F('sin', u)), tan:u => O('^', F('sec', u), N(2)), cot:u => neg(O('^', F('cosec', u), N(2))), sec:u => O('*', F('sec', u), F('tan', u)), cosec:u => neg(O('*', F('cosec', u), F('cot', u))),
    sinh:u => F('cosh', u), cosh:u => F('sinh', u), tanh:u => O('/', N(1), O('^', F('cosh', u), N(2))), asin:u => O('/', N(1), F('sqrt', O('-', N(1), O('^', u, N(2))))), acos:u => neg(O('/', N(1), F('sqrt', O('-', N(1), O('^', u, N(2)))))), atan:u => O('/', N(1), O('+', N(1), O('^', u, N(2)))),
    ln:u => O('/', N(1), u), log:u => O('/', N(1), O('*', u, F('ln', N(10)))), exp:u => F('exp', u), sqrt:u => O('/', N(1), O('*', N(2), F('sqrt', u))) };
  function diff(n, x) {
    if (!has(n, x)) return N(0); if (n.t === 'v') return N(1); if (n.t === 'neg') return neg(diff(n.a, x));
    if (n.t === 'op') { const a = n.a, b = n.b, da = () => diff(a, x), db = () => diff(b, x);
      if (n.o === '+' || n.o === '-') return O(n.o, da(), db()); if (n.o === '*') return O('+', O('*', da(), b), O('*', a, db()));
      if (n.o === '/') return !has(b, x) ? O('/', da(), b) : O('/', O('-', O('*', da(), b), O('*', a, db())), O('^', b, N(2)));
      if (!has(b, x)) return O('*', O('*', b, O('^', a, O('-', b, N(1)))), da());
      if (!has(a, x)) return O('*', O('*', n, a.t === 'v' && a.n === 'e' ? N(1) : F('ln', a)), db());
      return O('*', n, O('+', O('*', db(), F('ln', a)), O('/', O('*', b, da()), a))); }
    if (n.t === 'f' && D[n.n]) return O('*', D[n.n](n.a[0]), diff(n.a[0], x)); return E('I can\'t differentiate this');
  }
  function str(n, lv) { lv = lv || 0; const br = (s, me) => me < lv ? '(' + s + ')' : s;
    if (n.t === 'n') return n.v < 0 ? br(fmt(n.v), 1) : fmt(n.v); if (n.t === 'v') return n.n; if (n.t === 'neg') return br('-' + str(n.a, 2), 1); if (n.t === 'pct') return str(n.a, 4) + '%'; if (n.t === 'deg') return str(n.a, 4) + '°';
    if (n.t === 'f') { const nm = { sqrt:'√', cbrt:'∛', asin:'sin⁻¹', acos:'cos⁻¹', atan:'tan⁻¹', ncr:'nCr', npr:'nPr' }[n.n] || n.n; if (n.n === 'fact') return str(n.a[0], 5) + '!'; if (n.n === 'abs') return '|' + str(n.a[0]) + '|'; if (n.n === 'exp') return 'e^(' + str(n.a[0]) + ')'; return nm + '(' + n.a.map(a => str(a)).join(', ') + ')'; }
    const { o, a, b } = n; if (o === '+' || o === '-') return br(str(a, 1) + ' ' + o + ' ' + str(b, 2), 1);
    if (o === '*') { const l = str(a, 2), r = str(b, b.t === 'op' && b.o === '*' ? 2 : 3), glue = /^[\d√∛]/.test(r) && !(isN(a) && /^[√∛]/.test(r)) ? '×' : /^[(|]/.test(r) ? '' : /^[a-zπ]{2,}/.test(r) || !isN(a) ? ' ' : ''; return br(l + glue + r, 2); }
    if (o === '/') return br(str(a, 2) + ' / ' + str(b, 3), 2);
    if (a.t === 'f' && /^(sin|cos|tan|cot|sec|cosec|sinh|cosh|tanh|ln|log)$/.test(a.n) && isN(b) && near(b.v) && b.v > 0) return a.n + sup(b.v) + '(' + str(a.a[0]) + ')';
    const s = str(a, 4); return br(isN(b) && near(b.v) ? s + sup(b.v) : s + '^' + (isN(b) && b.v > 0 || b.t === 'v' ? str(b) : '(' + str(b) + ')'), 3); }
  // polynomial coefficients [c0, c1, ...] or null
  function poly(n, x) { const add = (p, q, s) => { const r = []; for (let i = 0; i < Math.max(p.length, q.length); i++) r[i] = (p[i] || 0) + s * (q[i] || 0); return r; }, mul = (p, q) => { const r = Array(p.length + q.length - 1).fill(0); p.forEach((a, i) => q.forEach((b, j) => r[i + j] += a * b)); return r; };
    if (!has(n, x)) return [ev(n)]; if (n.t === 'v') return [0, 1]; if (n.t === 'neg') { const p = poly(n.a, x); return p && p.map(c => -c); } if (n.t !== 'op') return null;
    const p = poly(n.a, x); if (!p) return null; if (n.o === '^') { if (has(n.b, x)) return null; const k = ev(n.b); if (!near(k) || k < 0 || k > 12) return null; let r = [1]; for (let i = 0; i < Math.round(k); i++) r = mul(r, p); return r; }
    if (n.o === '/') { if (has(n.b, x)) return null; const d = ev(n.b); return d ? p.map(c => c / d) : null; } const q = poly(n.b, x); if (!q) return null; return n.o === '*' ? mul(p, q) : add(p, q, n.o === '+' ? 1 : -1); }
  function roots(c) { c = c.slice(); const mx = Math.max(...c.map(Math.abs)); while (c.length > 1 && Math.abs(c[c.length-1]) < 1e-12 * mx) c.pop(); const n = c.length - 1;
    if (n < 1) return null; if (n === 1) return [[-c[0] / c[1], 0]];
    if (n === 2) { const [C, B, A] = c; let d = B*B - 4*A*C; if (Math.abs(d) < 1e-12 * Math.max(B*B, Math.abs(4*A*C))) d = 0; if (d < 0) return [[-B/(2*A), Math.sqrt(-d)/Math.abs(2*A)], [-B/(2*A), -Math.sqrt(-d)/Math.abs(2*A)]]; if (!d) return [[-B/(2*A), 0], [-B/(2*A), 0]]; const q = -(B + (B < 0 ? -1 : 1) * Math.sqrt(d)) / 2; return [[q / A, 0], [C / q, 0]].sort((a, b) => a[0] - b[0]); }
    const a = c.map(v => v / c[n]), R = 1 + Math.max(...a.slice(0, n).map(Math.abs)); let z = a.slice(0, n).map((_, i) => [R * .6 * Math.cos(2 * Math.PI * i / n + .4), R * .6 * Math.sin(2 * Math.PI * i / n + .4)]);
    const mul = (p, q) => [p[0]*q[0] - p[1]*q[1], p[0]*q[1] + p[1]*q[0]], div = (p, q) => { const d = q[0]*q[0] + q[1]*q[1]; return [(p[0]*q[0] + p[1]*q[1]) / d, (p[1]*q[0] - p[0]*q[1]) / d]; }, val = y => { let r = [1, 0]; for (let i = n - 1; i >= 0; i--) { r = mul(r, y); r[0] += a[i]; } return r; };
    for (let it = 0; it < 2000; it++) { let mv = 0; z = z.map((y, i) => { let d = [1, 0]; z.forEach((w, j) => { if (j !== i) d = mul(d, [y[0] - w[0], y[1] - w[1]]); }); const s = div(val(y), d); mv = Math.max(mv, Math.hypot(...s)); return [y[0] - s[0], y[1] - s[1]]; }); if (mv < 1e-15 * R) break; }
    return z.map(y => { const s = Math.max(1, Math.hypot(...y)); let [r, i] = y; if (Math.abs(i) < 1e-6 * s) i = 0; for (const e of [1, 1000]) if (Math.abs(r * e - Math.round(r * e)) < 2e-6 * e) { const q = Math.round(r * e) / e; if (!i && Math.hypot(...val([q, 0])) < 1e-8 * Math.pow(R, 2)) r = q; } if (Math.abs(r) < 1e-9 * s) r = 0; return [r, i]; }).sort((p, q) => p[0] - q[0] || p[1] - q[1]); }
  function linsolve(A, b) { const n = A.length, M = A.map((r, i) => r.concat(b[i])), w = A[0].length; let row = 0;
    for (let c = 0; c < w && row < n; c++) { let p = row; for (let i = row; i < n; i++) if (Math.abs(M[i][c]) > Math.abs(M[p][c])) p = i; if (Math.abs(M[p][c]) < 1e-10) continue; [M[p], M[row]] = [M[row], M[p]]; for (let i = 0; i < n; i++) if (i !== row) { const f = M[i][c] / M[row][c]; for (let j = c; j <= w; j++) M[i][j] -= f * M[row][j]; } row++; }
    for (let i = row; i < n; i++) if (Math.abs(M[i][w]) > 1e-9) return 'none'; if (row < w) return 'many'; return M.slice(0, w).map((r, i) => r[w] / r[i]); }
  function det(M) { M = M.map(r => r.slice()); let d = 1; const n = M.length; for (let c = 0; c < n; c++) { let p = c; for (let i = c; i < n; i++) if (Math.abs(M[i][c]) > Math.abs(M[p][c])) p = i; if (Math.abs(M[p][c]) < 1e-12) return 0; if (p !== c) { [M[p], M[c]] = [M[c], M[p]]; d = -d; } d *= M[c][c]; for (let i = c + 1; i < n; i++) { const f = M[i][c] / M[c][c]; for (let j = c; j < n; j++) M[i][j] -= f * M[c][j]; } } return d; }
  function rank(M) { M = M.map(r => r.slice()); let row = 0; for (let c = 0; c < M[0].length && row < M.length; c++) { let p = row; for (let i = row; i < M.length; i++) if (Math.abs(M[i][c]) > Math.abs(M[p][c])) p = i; if (Math.abs(M[p][c]) < 1e-9) continue; [M[p], M[row]] = [M[row], M[p]]; for (let i = row + 1; i < M.length; i++) { const f = M[i][c] / M[row][c]; for (let j = c; j < M[0].length; j++) M[i][j] -= f * M[row][j]; } row++; } return row; }
  // characteristic polynomial (Faddeev-LeVerrier), c0..cn
  function charpoly(A) { const n = A.length, c = Array(n + 1).fill(0); c[n] = 1; let M = A.map(r => r.map(() => 0)); for (let k = 1; k <= n; k++) { const P = A.map((r, i) => r.map((_, j) => A[i].reduce((s, v, l) => s + v * M[l][j], 0))); M = P.map((r, i) => r.map((v, j) => v + (i === j ? c[n - k + 1] : 0))); const T = A.map((r, i) => r.reduce((s, v, l) => s + v * M[l][i], 0)).reduce((a, b) => a + b, 0); c[n - k] = -T / k; } return c; }
  // Gauss-Legendre, twice with different splits; the two must agree
  function integ(f, a, b) { const X = [.1488743389816312, .4333953941292472, .6794095682990244, .8650633666889845, .9739065285171717], W = [.2955242247147529, .2692667193099963, .219086362515982, .1494513491505806, .0666713443086881];
    const run = n => { let s = 0; const h = (b - a) / n; for (let i = 0; i < n; i++) { const m = a + h * (i + .5); for (let j = 0; j < 5; j++) s += W[j] * (f(m + X[j] * h / 2) + f(m - X[j] * h / 2)); } return s * h / 2; };
    const p = run(64), q = run(151); const g = f; f = x => Math.abs(g(x)); const u = run(64), v = run(151); return isFinite(p) && Math.abs(u - v) < 1e-4 * Math.max(1e-9, Math.abs(v)) + 1e-9 && Math.abs(p - q) < 1e-7 * Math.max(1, Math.abs(q)) ? (Math.abs(q) < 1e-12 ? 0 : q) : E('This integral does not settle to a value (the function may go to infinity in the limits)'); }
  // indefinite integral of sums of simple terms; checked by differentiating back
  function anti(n, x) {
    if (!has(n, x)) return O('*', n, { t:'v', n:x }); if (n.t === 'neg') return neg(anti(n.a, x)); const X = { t:'v', n:x };
    if (n.t === 'op') { if (n.o === '+' || n.o === '-') return O(n.o, anti(n.a, x), anti(n.b, x)); if (n.o === '*' && !has(n.a, x)) return O('*', n.a, anti(n.b, x)); if (n.o === '*' && !has(n.b, x)) return O('*', n.b, anti(n.a, x)); if (n.o === '/' && !has(n.b, x)) return O('/', anti(n.a, x), n.b); if (n.o === '/' && !has(n.a, x) && !isN(n.a, 1)) return O('*', n.a, anti(O('/', N(1), n.b), x)); }
    const p = poly(n, x); if (p) return p.map((c, i) => c ? O('/', O('*', N(c), O('^', X, N(i + 1))), N(i + 1)) : N(0)).reverse().reduce((a, b) => O('+', a, b));
    const lin = u => { const q = poly(u, x); return q && q.length === 2 && q[1] ? q[1] : 0; }, by = (r, k) => simp(O('/', r, N(k))), Ln = u => F('ln', F('abs', u));
    if (n.t === 'f') { const u = n.a[0], k = lin(u); if (k) { const t = { sin:() => neg(F('cos', u)), cos:() => F('sin', u), tan:() => Ln(F('sec', u)), cot:() => Ln(F('sin', u)), sec:() => Ln(O('+', F('sec', u), F('tan', u))), exp:() => F('exp', u), sinh:() => F('cosh', u), cosh:() => F('sinh', u), sqrt:() => O('/', O('*', N(2), O('^', u, O('/', N(3), N(2)))), N(3)), ln:() => O('-', O('*', u, F('ln', u)), u) }[n.n]; if (t) return by(t(), k); } }
    if (n.t === 'op' && n.o === '^') { if (n.a.t === 'v' && n.a.n === 'e' && lin(n.b)) return by(n, lin(n.b)); if (!has(n.a, x) && lin(n.b)) return by(O('/', n, F('ln', n.a)), lin(n.b));
      if (!has(n.b, x) && lin(n.a)) { const k = ev(n.b); return by(k === -1 ? Ln(n.a) : O('/', O('^', n.a, O('+', n.b, N(1))), O('+', n.b, N(1))), lin(n.a)); }
      if (isN(n.b, 2) && n.a.t === 'f' && lin(n.a.a[0])) { const u = n.a.a[0], k = lin(u); if (n.a.n === 'sec') return by(F('tan', u), k); if (n.a.n === 'cosec') return by(neg(F('cot', u)), k);
        if (n.a.n === 'sin' || n.a.n === 'cos') return O(n.a.n === 'sin' ? '-' : '+', O('/', X, N(2)), O('/', F('sin', simp(O('*', N(2), u))), N(4 * k))); } }
    if (n.t === 'op' && n.o === '/' && isN(n.a, 1)) { if (lin(n.b)) return by(Ln(n.b), lin(n.b)); const q = poly(n.b, x); if (q && q.length === 3 && !q[1] && q[0] > 0 && q[2] > 0) { const r = Math.sqrt(q[2] / q[0]); if (near(r)) return by(F('atan', O('*', N(r), X)), r * q[0]); if (near(1 / r)) return by(F('atan', O('/', X, N(Math.round(1 / r)))), r * q[0]); }
      if (n.b.t === 'op' && n.b.o === '^' && !has(n.b.b, x) && lin(n.b.a)) return anti({ t:'op', o:'^', a:n.b.a, b:N(-ev(n.b.b)) }, x); }
    return E('I can\'t integrate this one without limits');
  }
  return { parse, ev, fmt, exact, frac, diff, simp, str, poly, roots, linsolve, det, rank, charpoly, integ, anti, has, near, sup };
})();
function calcEval(s, deg, ans) { const v = CX.ev(CX.parse(s), { deg, Ans: ans || 0 }); if (!isFinite(v)) throw new Error(isNaN(v) ? 'Not a number' : 'Too big'); return v; }

/* ---- typed maths questions ---- */
const MW = [[/\b(the )?(square root|sq\.? ?root|sqroot|root) (of )?/gi, ' sqrt '], [/\b(the )?cube root (of )?/gi, ' cbrt '], [/\b(sin|cos|tan|cot|sec|cosec) inverse( of)?\b|\binverse (sin|cos|tan|cot|sec|cosec)( of)?\b/gi, (m, a, b, c) => 'a' + (a || c).toLowerCase() + ' '],
  [/\bsquared?\b(?! root)/gi, '^2'], [/\bcubed?\b(?! root)/gi, '^3'], [/\b(raised )?to the power( of)?\b|\bpower\b/gi, '^'], [/(\d)\s*(%|percent|per cent)\s*of\b/gi, '$1/100*'], [/\bpercent\b/gi, '%'], [/\bdivided by\b|\bupon\b/gi, '/'], [/\b(multiplied by|times|into)\b/gi, '*'], [/\bplus\b/gi, '+'], [/\bminus\b/gi, '-'], [/\bfactorial( of)? (\d+)/gi, '$2!'], [/(\d+) factorial\b/gi, '$1!'],
  [/\b(degrees?|deg)\b/gi, '°'], [/\b(sine|cosine|tangent)\b/gi, m => m.slice(0, 3).toLowerCase()], [/\b(log|ln|sin|cos|tan|sqrt|exp) of\b/gi, '$1 '], [/\blog (?:base |to the base )(\d+) (?:of )?(\d+(?:\.\d+)?)/gi, 'logb($1,$2)'], [/\blog (\d+(?:\.\d+)?) (?:to )?(?:the )?base (\d+)/gi, 'logb($2,$1)'], [/(\d)\s*[x×X]\s*(?=[\d(.])/g, '$1*'], [/(\d),(?=\d{3}\b)/g, '$1'], [/×\s*10\s*\^/g, '*10^']];
const mwords = s => MW.reduce((t, [a, b]) => t.replace(a, b), s);
const mres = v => { const f = CX.fmt(v), e = CX.near(v) ? '' : CX.exact(v); return `**${f}**${e && e !== f ? ` (= ${e})` : ''}`; };
function mathAnswer(text) { try { return mathAnswer0(text); } catch (e) { return ''; } }
function mathAnswer0(text) {
  let q = text.replace(/[?=\s]+$/, '').replace(/[’`]/g, "'").trim(); if (!/\d|[a-z]\s*[=^²³]|sin|cos|tan|\bx\b|e\^/i.test(q) || q.length > 300) return '';
  if (/^\d{1,4}[-/.]\d{1,2}[-/.]\d{2,4}$/.test(q)) return '';
  q = q.replace(/^(hey|hi|ok|please|pls|bro|can you|could you)[,\s]+/i, '').replace(/^(what'?s|what is|what are|whats|calculate|compute|evaluate|find|solve|simplify|work out|how much is|tell me|give me)\s+/i, m => /solve/i.test(m) ? 'solve ' : '').replace(/^(calculate|find|the|value of|answer (of|to|for)|solution (of|to))\s+/gi, '').replace(/^(the )?value of\s+/i, '');
  let m;
  // matrices
  if (m = q.match(/^(?:the )?(det(?:erminant)?|inverse|rank|transpose|eigen ?values?)(?: of)?(?: the)?(?: matrix)?\s*[:=]?\s*([\[(].*|[-\d.][-\d.,;\s]*)$/i)) {
    const b = m[2]; let rows = /\]\s*,?\s*\[/.test(b) ? b.replace(/^\s*\[\s*(?=\[)|\]\s*(?=\]\s*$)/g, '').match(/\[[^\]]*\]/g).map(r => r.slice(1, -1)) : b.replace(/[\[\]()]/g, '').split(/;/);
    const M = rows.map(r => r.trim().split(/\s*,\s*|\s+/).map(x => calcEval(x))), n = M.length, w = M[0].length, k = m[1].toLowerCase(); if (!M.every(r => r.length === w) || n * w < 2) return '';
    const show = A => A.map(r => '[ ' + r.map(v => CX.frac(v) ? CX.exact(v) : CX.fmt(Math.abs(v) < 1e-12 ? 0 : v, 8)).join('   ') + ' ]').join('\n');
    if (k === 'rank') return `Rank = **${CX.rank(M)}**`; if (k === 'transpose') return 'Transpose:\n' + show(M[0].map((_, j) => M.map(r => r[j])));
    if (n !== w || n > 6) return 'This needs a square matrix (same number of rows and columns).'; const d = CX.det(M); const ds = CX.near(d, 1e-9) ? Math.round(d) : d;
    if (k.startsWith('det')) return `Determinant = ${mres(ds)}`;
    if (k === 'inverse') { if (Math.abs(d) < 1e-10) return 'Determinant = 0, so this matrix has **no inverse**.'; const cols = M.map((_, j) => CX.linsolve(M, M.map((_, i) => i === j ? 1 : 0))); return `Determinant = ${CX.fmt(ds)}\n**Inverse:**\n${show(M.map((_, i) => cols.map(c => c[i])))}`; }
    const c = CX.charpoly(M); return `Characteristic equation: ${polyStr(c, 'λ')} = 0\n**Eigenvalues:** ${CX.roots(c).map(rootStr).join(', ')}`;
  }
  // statistics
  if (m = q.match(/^(mean|average|median|mode|variance|standard deviation|std dev|sd|sum)(?: of)?\s*[:=]?\s*((?:-?[\d.]+[\s,]+(?:and )?)+-?[\d.]+)$/i)) {
    const v = m[2].split(/[\s,]+(?:and )?/).map(Number); if (v.some(isNaN)) return ''; const n = v.length, s = v.reduce((a, b) => a + b, 0), u = s / n, ss = v.reduce((a, b) => a + (b - u) * (b - u), 0), k = m[1].toLowerCase(), so = v.slice().sort((a, b) => a - b), f = CX.fmt;
    if (k === 'sum') return `Sum of ${n} values = **${f(s)}**`; if (/mean|aver/.test(k)) return `Mean = ${f(s)} / ${n} = **${f(u)}**`; if (k === 'median') return `In order: ${so.join(', ')}\nMedian = **${f(n % 2 ? so[(n-1)/2] : (so[n/2-1] + so[n/2]) / 2)}**`;
    if (k === 'mode') { const c = {}; v.forEach(x => c[x] = (c[x] || 0) + 1); const t = Math.max(...Object.values(c)); return t === 1 ? 'No mode: every value comes once.' : `Mode = **${Object.keys(c).filter(x => c[x] === t).join(', ')}** (${t} times)`; }
    const va = k === 'variance'; return `Mean = ${f(u)}, Σ(x − mean)² = ${f(ss)}, n = ${n}\n- Population (÷ n): **${f(va ? ss/n : Math.sqrt(ss/n))}**${n > 1 ? `\n- Sample (÷ (n − 1)): **${f(va ? ss/(n-1) : Math.sqrt(ss/(n-1)))}**` : ''}`;
  }
  // calculus (angles in radians)
  const VX = 'xytzuvwprsn'.split(''), which = (e, d) => { if (d) return d; const u = [...new Set(CX.parse(e, VX, true) && e.replace(/[a-z]{2,}/gi, ' ').match(/[a-df-z]/gi) || [])].filter(c => VX.includes(c)); return u.length === 1 ? u[0] : u.includes('x') ? 'x' : ''; };
  q = q.replace(/^∫/, 'integrate ');
  if (m = q.match(/^(?:solve )?(?:(?:the )?(?:derivative|differentiation)(?: of)?|differentiate|d\s*\/\s*d([a-z])(?: of)?)\s+?(.+?)(?:\s+(?:with respect to|wrt|w\.r\.t\.?)\s+([a-z]))?(?:\s+at\s+(?:[a-z]\s*=\s*)?(-?[\d.]+))?$/i)) {
    const e = mwords(m[2]).trim(), x = which(e, m[1] || m[3]); if (!x) return ''; const a = CX.parse(e, [x], true), d = CX.simp(CX.diff(CX.simp(a), x)), p = CX.poly(a, x), ds = p ? polyStr(CX.poly(d, x) || [0], x) : CX.str(d);
    for (const t of [.37, .81]) { const h = 1e-5, g = v => CX.ev(a, { [x]:v }); let nu, sy; try { nu = (g(t + h) - g(t - h)) / (2 * h); sy = CX.ev(d, { [x]:t }); } catch (err) { continue; } if (Math.abs(nu - sy) > 1e-4 * Math.max(1, Math.abs(sy))) return ''; }
    return `d/d${x} of ${CX.str(a)}\n= **${ds}**${m[4] ? `\nAt ${x} = ${m[4]}: ${mres(CX.ev(d, { [x]:+m[4] }))}` : ''}`;
  }
  if (m = q.match(/^(?:solve )?(?:(?:the )?integral(?: of)?|integrate|integration(?: of)?)\s+(.+)$/i)) {
    let r = mwords(m[1]), lo, hi, x = ''; const L = r.match(/\s*\(?\b(?:from|between|limits?:?)\s+(.+?)\s+(?:to|and)\s+(.+?)\)?$/i); if (L) { const c = s => calcEval(s.replace(/^[a-z]\s*=\s*/i, '')); lo = c(L[1]); hi = c(L[2]); r = r.slice(0, L.index); }
    r = r.replace(/\s*\bd([a-z])\s*$/i, (_, v) => (x = v, '')).replace(/\s+(?:with respect to|wrt)\s+([a-z])$/i, (_, v) => (x = v, '')); x = which(r, x); if (!x && !L) return ''; x = x || 'x';
    const a = CX.parse(r, [x], true);
    if (L) { const v = CX.integ(t => CX.ev(a, { [x]:t }), lo, hi); return `∫ ${CX.str(a)} d${x}, from ${CX.fmt(lo)} to ${CX.fmt(hi)}\n= ${mres(+v.toPrecision(11))}`; }
    const g = CX.simp(CX.anti(CX.simp(a), x)); for (const t of [.37, .81, 1.3]) { const h = 1e-5; let nu, f; try { nu = (CX.ev(g, { [x]:t + h }) - CX.ev(g, { [x]:t - h })) / (2 * h); f = CX.ev(a, { [x]:t }); } catch (e) { continue; } if (Math.abs(nu - f) > 1e-4 * Math.max(1, Math.abs(f))) return ''; }
    const p = CX.poly(a, x); return `∫ ${CX.str(a)} d${x}\n= **${p ? polyStr([0].concat(p.map((c, i) => c / (i + 1))), x) : CX.str(g)} + C**`;
  }
  // equations
  const eq = q.replace(/^solve\s+/i, '').replace(/^(for|the|equations?|roots? of|quadratic|cubic|simultaneous)\s+/gi, '').replace(/^(the )?(equations?|roots of|quadratic|cubic)( equations?)?\s*:?\s*/i, '').replace(/\s*(,|and)?\s*(find|for|solve for)\s+[a-z](\s*(,|and)\s*[a-z])*\s*$/i, '');
  if (/=/.test(eq)) {
    const es = eq.split(/\s*(?:[,;\n]|\band\b)\s*/).filter(Boolean); if (!es.every(s => (s.match(/=/g) || []).length === 1)) return '';
    const T = es.map(s => mwords(s.replace(/(\d)\s+x\b/g, '$1x')).split('=')), L = 'abcdfghjklmnpqrstuvwxyz'.split(''), vs = [...new Set(T.flat().join(' ').replace(/(asin|acos|atan|sinh|cosh|tanh|cosec|sin|cos|tan|cot|sec|sqrt|cbrt|log|ln|exp|abs|pi)/gi, ' ').match(/[a-df-z]/g) || [])].sort(); if (!vs.length || vs.length > 5) return '';
    const P = T.map(([a, b]) => ({ t:'op', o:'-', a:CX.parse(a, L, true), b:CX.parse(b, L, true) }));
    if (es.length === 1 && vs.length === 1) { const c = CX.poly(P[0], vs[0]); if (!c) return ''; while (c.length > 1 && Math.abs(c[c.length-1]) < 1e-12) c.pop(); if (c.length > 7) return ''; if (c.length === 1) return Math.abs(c[0]) < 1e-12 ? `True for every value of ${vs[0]}.` : 'No solution.';
      const r = CX.roots(c), same = new Set(r.map(rootStr)), dis = c.length === 3 ? c[1]*c[1] - 4*c[2]*c[0] : null, lhs = polyStr(c, vs[0]);
      return `${lhs} = 0${dis !== null ? `\nb² − 4ac = ${CX.fmt(dis)}${dis < 0 ? ' (negative, so the roots are complex)' : ''}` : ''}\n${[...same].map(s => `**${vs[0]} = ${s}**`).join('\n')}${same.size < r.length ? ' (repeated root)' : ''}`; }
    if (es.length !== vs.length) return ''; const z = Object.fromEntries(vs.map(v => [v, 0])), at = (p, e) => CX.ev(p, Object.assign({}, z, e)), A = [], B = [];
    for (const p of P) { const c0 = at(p, {}), row = vs.map(v => at(p, { [v]:1 }) - c0), t = Object.fromEntries(vs.map((v, i) => [v, 1.7 + i * .9])); if (Math.abs(at(p, t) - c0 - row.reduce((s, c, i) => s + c * t[vs[i]], 0)) > 1e-8) return ''; A.push(row); B.push(-c0); }
    const s = CX.linsolve(A, B); return s === 'none' ? 'These equations have **no solution** (they contradict each other).' : s === 'many' ? 'These equations have **infinitely many solutions** (they are not independent).' : vs.map((v, i) => `${v} = ${mres(Math.abs(s[i]) < 1e-12 ? 0 : s[i])}`).join('\n');
  }
  // plain calculation
  let e = mwords(eq.replace(/=\s*$/, '')).trim(); const rad = /\bradians?\b|\brad\b/i.test(e) || /\bpi\b|π/i.test(e); e = e.replace(/\bradians?\b|\brad\b/gi, '');
  const ex = e.replace(/\b(a?(sin|cos|tan|cot|sec|cosec)h?|sqrt|cbrt|logb?|ln|log2|exp|abs|root|n[cp]r|pi|max|min|gcd|lcm)\b|\d+\s*[CP]\s*\d+|\be\b/gi, ' ');
  if (/[a-z]/i.test(ex) || !/[-+*/^!%√∛²³×÷°]|sin|cos|tan|cot|sec|log|ln|exp|sqrt|cbrt|abs|root|\d\s*[CP]\s*\d|n[cp]r|max|min|gcd|lcm/i.test(e) || !/\d|pi|π|\be\b/.test(e) || /^[-+]?[\d.\s]+%?$/.test(e)) return '';
  const trig = /sin|cos|tan|cot|sec/i.test(e) && !/h\b/.test(e), deg = trig && !rad, tr = CX.parse(e), v = CX.ev(tr, { deg }); if (!isFinite(v)) return '';
  return `${CX.str(tr)} = ${mres(v)}${trig ? `\nAngles in ${deg ? 'degrees' : 'radians'}.` : ''}`;
}
function polyStr(c, x) { const o = []; for (let i = c.length - 1; i >= 0; i--) { const v = Math.abs(c[i]) < 1e-12 ? 0 : c[i]; if (!v) continue; const a = Math.abs(v), f = CX.frac(a, 60), s = f ? (i ? `(${f[0]}/${f[1]})` : f[0] + '/' + f[1]) : CX.fmt(a, 8); o.push((o.length ? (v < 0 ? ' - ' : ' + ') : v < 0 ? '-' : '') + (i && a === 1 ? '' : s) + (i ? x + (i > 1 ? CX.sup(i) : '') : '')); } return o.join('') || '0'; }
function rootStr([r, i]) { const s = v => { const f = CX.fmt(v, 8), e = CX.near(v, 1e-9) ? '' : CX.exact(v); return e ? `${CX.fmt(v, 6)} (= ${e})` : f; }; return i ? `${CX.near(r, 1e-12) && !Math.round(r) ? '' : CX.fmt(r, 7) + ' '}${i < 0 ? '- ' : r ? '+ ' : ''}${CX.fmt(Math.abs(i), 7)}i` : s(r); }

/* ---- calculator screen ---- */
let cal = { s:'', deg:true, inv:false, ans:0, mem:0, hist:[], fr:false, last:null };
try { Object.assign(cal, JSON.parse(localStorage.getItem('calc') || '{}')); } catch (e) {}
const calSave = () => { try { localStorage.setItem('calc', JSON.stringify({ deg:cal.deg, ans:cal.ans, mem:cal.mem, hist:cal.hist.slice(0, 20) })); } catch (e) {} };
const CAL_KEYS = [
  ['INV', 'DEG', 'HIST', '⌫', 'AC'],
  ['sin', 'cos', 'tan', 'log', 'ln'], ['x²', 'xʸ', '√', '1/x', '|x|'], ['(', ')', 'n!', 'nCr', 'π'],
  ['7', '8', '9', '÷', '%'], ['4', '5', '6', '×', 'e'], ['1', '2', '3', '−', '×10ˣ'], ['0', '.', 'Ans', '+', '='], ['M+', 'M−', 'MR', 'MC', 'S⇔D']];
const CAL_INV = { sin:'sin⁻¹', cos:'cos⁻¹', tan:'tan⁻¹', log:'10ˣ', ln:'eˣ', 'x²':'x³', 'xʸ':'ʸ√x', '√':'∛', '1/x':'log₂', '|x|':'sinh', '(':'cosh', ')':'tanh', nCr:'nPr', 'n!':',' };
const CAL_INS = { sin:'sin(', cos:'cos(', tan:'tan(', log:'log(', ln:'ln(', 'x²':'²', 'x³':'³', 'xʸ':'^', '√':'√(', '∛':'∛(', '1/x':'^(-1)', '|x|':'abs(', 'n!':'!', nCr:'C', nPr:'P', '−':'-', '×10ˣ':'×10^', 'sin⁻¹':'sin⁻¹(', 'cos⁻¹':'cos⁻¹(', 'tan⁻¹':'tan⁻¹(', '10ˣ':'10^', 'eˣ':'e^', 'ʸ√x':'root(', 'log₂':'log2(', sinh:'sinh(', cosh:'cosh(', tanh:'tanh(' };
function calcSheet() {
  sheet(`<h2>Calculator</h2><div class="modepill"><button id="cT0" onclick="calcTab(0)">Scientific</button><button id="cT1" onclick="calcTab(1)">Equations, calculus, matrix</button></div><div id="calcBox"></div>`); calcTab(0);
}
function calcTab(k) {
  $('#cT0').classList.toggle('on', !k); $('#cT1').classList.toggle('on', !!k);
  if (k) { $('#calcBox').innerHTML = `<div style="display:flex;flex-direction:column;gap:12px"><input id="cxIn" placeholder="e.g. x^2 - 5x + 6 = 0" autocapitalize="off" autocomplete="off" spellcheck="false" oninput="cxGo()">
      <div class="card" id="cxOut" style="line-height:1.7;min-height:56px;user-select:text"><div class="w">Type a problem, or tap an example.</div></div>
      <div class="chips">${['x^2 - 5x + 6 = 0', '2x + 3y = 7, x - y = 1', 'x^3 - 6x^2 + 11x - 6 = 0', 'integrate x^2 + 3x from 0 to 4', 'integrate sin 2x dx', 'derivative of x^3 sin x', 'det [[2,1],[3,4]]', 'inverse [[4,7],[2,6]]', 'eigenvalues [[2,1],[1,2]]', 'standard deviation of 4, 8, 6, 5, 3', '4 pole 50 Hz motor runs at 1440 rpm, find slip'].map(x => `<button class="chip" onclick="$('#cxIn').value=this.textContent; cxGo()">${esc(x)}</button>`).join('')}</div></div>`; return; }
  $('#calcBox').innerHTML = `<div class="card" style="padding:14px 18px"><div style="display:flex;justify-content:space-between;font-size:12px;color:var(--muted)"><span id="cMode"></span><span id="cMem"></span></div>
      <input id="cIn" inputmode="none" autocomplete="off" spellcheck="false" style="background:none;box-shadow:none;border-radius:0;padding:0;height:44px;text-align:right;font-size:24px" oninput="cal.s=this.value; calShow()" onkeydown="if(event.key==='Enter')calKey('=')">
      <div id="cOut" class="serif num" style="text-align:right;font-size:34px;min-height:42px;line-height:1.2;overflow-x:auto;white-space:nowrap;user-select:text"></div></div>
    <div id="cHist"></div><div id="cKeys" style="display:grid;grid-template-columns:repeat(5,1fr);gap:7px;margin-top:10px"></div>`;
  const i = $('#cIn'); i.value = cal.s; calKeys(); calShow(); i.focus();
}
function cxGo() { const q = $('#cxIn').value, a = mathAnswer(q) || (typeof solveProblem === 'function' ? solveProblem(q) : ''); $('#cxOut').innerHTML = a ? md(a) : `<div class="w">${q.trim() ? 'Not understood yet. Finish typing, or check the format with an example below.' : 'Type a problem, or tap an example.'}</div>`; }
function calKeys() {
  $('#cKeys').innerHTML = CAL_KEYS.map((r, ri) => r.map(k0 => { const k = cal.inv && CAL_INV[k0] || k0, lab = k0 === 'DEG' ? (cal.deg ? 'DEG' : 'RAD') : k, num = /^[\d.]$/.test(k0);
    return `<button class="pill" onclick="calKey('${k}')" style="height:${ri < 4 || ri === 8 ? 42 : 52}px;border-radius:16px;padding:0;font-size:${num ? 20 : 15}px;${k0 === '=' ? 'background:#fff;color:#000;font-size:22px' : k0 === 'AC' ? 'color:var(--red)' : num ? '' : 'background:var(--s1);box-shadow:inset 0 0 0 1px var(--line)'}${k0 === 'INV' && cal.inv ? ';background:#fff;color:#000' : ''}">${lab}</button>`; }).join('')).join('');
  $('#cMode').textContent = cal.deg ? 'Degrees' : 'Radians'; $('#cMem').textContent = cal.mem ? 'M = ' + CX.fmt(cal.mem) : '';
}
function calPut(t) { const i = $('#cIn'); if (cal.last) { cal.s = /^[-+×÷^%!²³CP]|^×10/.test(t) ? 'Ans' : ''; i.value = cal.s; i.setSelectionRange(cal.s.length, cal.s.length); cal.last = null; }
  const a = i.selectionStart === null ? i.value.length : i.selectionStart, b = i.selectionEnd === null ? a : i.selectionEnd; i.value = i.value.slice(0, a) + t + i.value.slice(b); cal.s = i.value; i.setSelectionRange(a + t.length, a + t.length); i.focus(); calShow(); }
function calKey(k) {
  const i = $('#cIn');
  if (k === 'INV') { cal.inv = !cal.inv; return calKeys(); } if (k === 'DEG') { cal.deg = !cal.deg; cal.last = null; calSave(); calKeys(); return calShow(); }
  if (k === 'AC') { cal.s = i.value = ''; cal.last = null; return calShow(); }
  if (k === '⌫') { if (cal.last) { cal.last = null; return calShow(); } const a = i.selectionStart, b = i.selectionEnd, pre = i.value.slice(0, a), m = a === b ? (pre.match(/(sin⁻¹|cos⁻¹|tan⁻¹|sinh|cosh|tanh|sin|cos|tan|log2|log|ln|abs|root|√|∛)\($|Ans$|×10\^$/) || [pre.slice(-1)])[0].length : 0;
    i.value = i.value.slice(0, a - m) + i.value.slice(b); cal.s = i.value; i.setSelectionRange(a - m, a - m); i.focus(); return calShow(); }
  if (k === 'HIST') { const h = $('#cHist'); h.innerHTML = h.innerHTML ? '' : cal.hist.length ? `<div class="group" style="margin-top:10px;max-height:220px;overflow:auto">${cal.hist.map((x, n) => `<button class="item" style="min-height:48px" onclick="calUse(${n})"><div class="tx"><b>${esc(x[1])}</b><span>${esc(x[0])}</span></div></button>`).join('')}</div>` : '<div class="w" style="margin-top:10px;color:var(--muted)">No history yet.</div>'; return; }
  if (k === 'S⇔D') { cal.fr = !cal.fr; return calShow(); }
  const val = () => { try { return cal.last !== null && cal.last ? cal.last.v : calcEval(cal.s, cal.deg, cal.ans); } catch (e) { return null; } };
  if (k === 'MC') { cal.mem = 0; calSave(); return calKeys(); } if (k === 'MR') return calPut(cal.mem < 0 ? '(' + calPlain(cal.mem) + ')' : calPlain(cal.mem));
  if (k === 'M+' || k === 'M−') { const v = val(); if (v === null) return toast('Nothing to store'); cal.mem += k === 'M+' ? v : -v; calSave(); return calKeys(); }
  if (k === '=') { if (!cal.s.trim()) return; try { const v = calcEval(cal.s, cal.deg, cal.ans); cal.last = { v }; cal.hist.unshift([cal.s, CX.fmt(v)]); cal.hist = cal.hist.slice(0, 20); cal.ans = v; cal.fr = false; calSave(); } catch (e) { $('#cOut').innerHTML = `<span style="font-size:15px;color:var(--red);font-family:var(--sans,inherit)">${esc(e.message)}</span>`; return; } return calShow(); }
  calPut(CAL_INS[k] || k); if (cal.inv) { cal.inv = false; calKeys(); }
}
const calPlain = v => { const [m, e] = v.toPrecision(12).split('e'); return +m + (e ? '×10^(' + +e + ')' : ''); };
function calUse(n) { cal.s = cal.hist[n][0]; cal.last = null; $('#cIn').value = cal.s; $('#cHist').innerHTML = ''; calShow(); $('#cIn').focus(); }
function calShow() {
  const o = $('#cOut'); if (!o) return; let v; if (cal.last) v = cal.last.v; else { if (document.activeElement === $('#cIn')) cal.s = $('#cIn').value; try { v = calcEval(cal.s, cal.deg, cal.ans); } catch (e) { o.textContent = ''; return; } }
  o.style.color = cal.last ? '#fff' : 'var(--dim)'; o.textContent = '= ' + (cal.fr && CX.exact(v) || CX.fmt(v));
}
