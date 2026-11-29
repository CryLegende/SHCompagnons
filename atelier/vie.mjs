// Passe de vie : appliquée par bbkit.project() à chaque description avant d'écrire le projet Blockbench.
//
// Pourquoi : le client relie deux poses en ligne droite à vitesse constante. Une animation écrite en quelques poses
// (les briques de _style.mjs) part et s'arrête d'un coup et fait demi-tour sans ralentir : c'est l'effet robot.
// Cette passe, sans rien changer aux descriptions :
//   1. remplace chaque trajet en ligne droite par une courbe (interpolation monotone de Fritsch-Carlson, tick par
//      tick) : vitesse continue d'une pose à l'autre, arrêt en douceur aux extrêmes et aux poses tenues, aucun
//      dépassement parasite. Une boucle se referme sans à-coup. Les clés « step » restent telles quelles.
//   2. fait traîner les pièces légères portées par une autre (oreilles, queue, antennes, feuille, pompon, plume,
//      mèche, ruban, moustaches, branchies, bonnet) : quand leur porteur tourne, elles restent un peu en arrière
//      puis le rattrapent (retard 0,1 s).
//   3. ajoute les os « ?nom » écrits par les briques (corps qui monte à chaque coup de patte) s'ils existent dans le
//      modèle, en s'ajoutant à ce que la description y met déjà ; les pattes posées hors du corps suivent ce mouvement.
// Une animation se soustrait aux points 2 et 3 avec « auto: false » (animations faites à la main, déjà travaillées).
// Le coût en paquets est ensuite réduit par bbmodel.mjs, qui ne garde que les poses nécessaires (voir --precision).

const TICK = 0.05;
const r3 = (t) => Math.round(t * 1000) / 1000;
export const PENDANTS = /^(oreille|queue|antenne|feuille|pompon|plume|meche|mèche|ruban|moustache|branchie|bonnet)/i;
const PATTES = /^(patte|jambe)/i;

/** Pentes de Fritsch-Carlson pour une composante (t croissants). loop : pente commune au début et à la fin. */
function pentes(ts, ys, loop) {
    const n = ts.length, d = [], m = new Array(n).fill(0);
    for (let k = 0; k < n - 1; k++) d.push((ys[k + 1] - ys[k]) / Math.max(1e-9, ts[k + 1] - ts[k]));
    const moyenne = (d0, d1, h0, h1) => {
        if (d0 * d1 <= 0) return 0;
        const w1 = 2 * h1 + h0, w2 = h1 + 2 * h0;
        return (w1 + w2) / (w1 / d0 + w2 / d1);
    };
    for (let k = 1; k < n - 1; k++) m[k] = moyenne(d[k - 1], d[k], ts[k] - ts[k - 1], ts[k + 1] - ts[k]);
    if (loop && n > 2) m[0] = m[n - 1] = moyenne(d[n - 2], d[0], ts[n - 1] - ts[n - 2], ts[1] - ts[0]);
    return m;
}

/**
 * Clés [t, [x,y,z], mode?] → une clé par tick entre la première et la dernière (avant et après : la valeur tenue).
 * Des clés au même instant (saut voulu) : la seconde l'emporte à partir de cet instant.
 */
export function courbe(keys, loop = false) {
    const ks = [...keys].sort((a, b) => a[0] - b[0]);
    const pts = [];
    for (const k of ks) { if (pts.length && Math.abs(pts[pts.length - 1][0] - k[0]) < 1e-6) pts[pts.length - 1] = [k[0], k[1]]; else pts.push([k[0], k[1]]); }
    if (pts.length < 2) return pts.map(([t, v]) => [r3(t), [...v]]);
    const ts = pts.map((p) => p[0]);
    const comps = [0, 1, 2].map((c) => { const ys = pts.map((p) => p[1][c]); return { ys, m: pentes(ts, ys, loop && Math.abs(ys[0] - ys[ys.length - 1]) < 1e-6) }; });
    const out = [];
    const t0 = ts[0], t1 = ts[ts.length - 1];
    for (let i = Math.ceil(t0 / TICK - 1e-6); i * TICK <= t1 + 1e-6; i++) {
        const t = Math.min(t1, i * TICK);
        let k = 0;
        while (k < ts.length - 2 && t > ts[k + 1]) k++;
        const h = ts[k + 1] - ts[k], s = h > 0 ? (t - ts[k]) / h : 0;
        const h00 = 2 * s ** 3 - 3 * s ** 2 + 1, h10 = s ** 3 - 2 * s ** 2 + s, h01 = -2 * s ** 3 + 3 * s ** 2, h11 = s ** 3 - s ** 2;
        out.push([r3(t), comps.map(({ ys, m }) => h00 * ys[k] + h10 * h * m[k] + h01 * ys[k + 1] + h11 * h * m[k + 1])]);
    }
    if (out.length && Math.abs(out[0][0] - t0) > 1e-6) out.unshift([r3(t0), [...pts[0][1]]]);
    if (Math.abs(out[out.length - 1][0] - t1) > 1e-6) out.push([r3(t1), [...pts[pts.length - 1][1]]]);
    return out;
}

/** Valeur d'une liste de clés denses (ligne droite entre deux clés, valeur tenue hors des bornes). */
export function lire(cles, t) {
    if (!cles.length) return null;
    if (t <= cles[0][0]) return cles[0][1];
    for (let i = 1; i < cles.length; i++) if (t <= cles[i][0] + 1e-9) {
        const [ta, a] = cles[i - 1], [tb, b] = cles[i], k = tb > ta ? (t - ta) / (tb - ta) : 1;
        return a.map((x, c) => x + (b[c] - x) * k);
    }
    return cles[cles.length - 1][1];
}

/** Réunit deux pistes du même canal : somme (rotation, position) ou produit (échelle), tick par tick. */
export function cumule(a, b, canal, longueur) {
    const A = courbe(a), B = courbe(b), out = [];
    const fin = Math.max(longueur || 0, A.length ? A[A.length - 1][0] : 0, B.length ? B[B.length - 1][0] : 0);
    for (let i = 0; i * TICK <= fin + 1e-6; i++) {
        const t = r3(i * TICK), va = lire(A, t), vb = lire(B, t);
        out.push([t, va.map((x, c) => (canal === 'scale' ? x * vb[c] : x + vb[c]))]);
    }
    return out;
}

const neutre = (canal) => (canal === 'scale' ? [1, 1, 1] : [0, 0, 0]);
const ancetres = (bones, id) => { const out = []; for (let p = bones[id] && bones[id].parent; p; p = bones[p] && bones[p].parent) out.push(p); return out; };

/** La description, animations passées par la vie. */
export function vie(def) {
    if (!def.animations) return def;
    const animations = {};
    for (const [nom, a] of Object.entries(def.animations)) {
        const L = a.length, loop = a.loop !== false, auto = a.auto !== false && def.vie !== false;
        const bones = {};
        const ajoute = (id, canal, keys) => {
            bones[id] = bones[id] || {};
            bones[id][canal] = bones[id][canal] ? cumule(bones[id][canal], keys, canal, L) : keys;
        };
        // 3. os facultatifs « ?nom » : ajoutés seulement si l'os existe
        const corpsAuto = {};
        for (const [id, ch] of Object.entries(a.bones || {})) {
            const vrai = id.startsWith('?') ? id.slice(1) : id;
            if (id.startsWith('?') && (!auto || !def.bones[vrai])) continue;
            for (const [canal, keys] of Object.entries(ch)) {
                ajoute(vrai, canal, keys);
                if (id.startsWith('?')) corpsAuto[vrai + '/' + canal] = keys;
            }
        }
        // 1. courbes
        for (const ch of Object.values(bones)) for (const [canal, keys] of Object.entries(ch)) {
            if (keys.some((k) => k[2] === 'step')) continue;
            ch[canal] = courbe(keys, loop);
        }
        if (auto) {
            // 3 (suite). Les pattes posées hors du corps suivent la montée du corps (sinon elles s'en détachent)
            const montee = corpsAuto['corps/position'];
            if (montee) for (const id of Object.keys(def.bones)) {
                if (!PATTES.test(id) || ancetres(def.bones, id).includes('corps') || id === 'corps') continue;
                ajoute(id, 'position', courbe(montee, loop));
            }
            // 2. pièces qui traînent derrière leur porteur
            const rot = (id, t) => { const k = bones[id] && bones[id].rotation; return k ? lire(k, t) : [0, 0, 0]; };
            for (const id of Object.keys(def.bones)) {
                if (!PENDANTS.test(id)) continue;
                const chaine = ancetres(def.bones, id);
                if (!chaine.some((p) => bones[p] && bones[p].rotation)) continue;
                const monde = (t) => chaine.reduce((s, p) => { const v = rot(p, t); return s.map((x, c) => x + v[c]); }, [0, 0, 0]);
                const lit = (t) => (loop ? monde(((t % L) + L) % L) : monde(Math.max(0, Math.min(L, t))));
                const traine = [];
                for (let i = 0; i * TICK <= L + 1e-6; i++) {
                    const t = r3(i * TICK), avant = lit(t - 0.1), maintenant = lit(t);
                    traine.push([t, avant.map((x, c) => 0.6 * (x - maintenant[c]))]);
                }
                if (traine.some(([, v]) => v.some((x) => Math.abs(x) > 0.3))) ajoute(id, 'rotation', traine);
            }
        }
        for (const ch of Object.values(bones)) for (const canal of Object.keys(ch)) if (!ch[canal].length) ch[canal] = [[0, neutre(canal)]];
        animations[nom] = { ...a, bones };
    }
    return { ...def, animations };
}
