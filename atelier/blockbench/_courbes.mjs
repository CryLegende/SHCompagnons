// Courbes d'animation des compagnons : des mouvements qui accélèrent et ralentissent, avec élan, dépassement,
// retombée, et des pièces qui suivent en retard, au lieu d'allers-retours en ligne droite d'une pose à l'autre.
// Repris de l'outil des PNJ du spawn (_tools/spawn-vie/modeles/_anim.mjs, mêmes noms), avec en plus les boucles
// (onde décalée, trace périodique) et la traîne d'une pièce portée par une autre.
//
// Pourquoi : le client relie deux poses en ligne droite à vitesse constante. Une animation écrite en quelques poses
// démarre et s'arrête d'un coup, fait demi-tour sans ralentir : c'est ce qui donne l'air robotique. Ici chaque
// mouvement est une courbe découpée tick par tick ; à la conversion (bbmodel.mjs) l'atelier ne garde que les poses
// nécessaires pour la suivre à la tolérance du modèle.
//
// Les règles (principes classiques de l'animation) :
//   1. Départs et arrivées en douceur, mais un geste vif garde une courbe franche (pas de sirop).
//   2. Élan avant un geste marqué : un petit recul de 3 à 5 ticks.
//   3. Dépassement puis retombée : le geste va un peu trop loin et revient se poser (un seul rebond).
//   4. Ce qui est au bout suit avec du retard et balance plus (oreilles, orange, feuille, queue).
//   5. Jamais de pose figée : la respiration et le poids vivent toujours.
//   6. Tout ne part pas au même tick : un ou deux ticks de décalage entre deux pièces.
//   7. Des arcs : une pièce tourne autour de son articulation.
//   8. Le poids : le corps monte et descend, s'écrase un peu en bas et s'étire en haut (volume gardé).
const TICK = 0.05;
const arrondi = (t) => Math.round(t * 1000) / 1000;

/** Courbes : u de 0 à 1 → avancement de 0 à 1. */
export const COURBES = {
    lineaire: (u) => u,
    // part et arrive en douceur
    douce: (u) => (u < 0.5 ? 4 * u * u * u : 1 - ((-2 * u + 2) ** 3) / 2),
    // part d'un coup, arrive en douceur (geste vif, chose lancée)
    vive: (u) => 1 - (1 - u) ** 3,
    // part en douceur, arrive d'un coup (chose qui tombe, qui claque)
    lourde: (u) => u * u * u,
};

class Piste {
    constructor(v) { this.v = [...v]; this.t = 0; this.cles = [[0, [...v]]]; }

    /** Reste sur la valeur courante jusqu'à l'instant t (secondes). */
    tient(t) { if (t > this.t + 1e-6) { this.t = arrondi(t); this.cles.push([this.t, [...this.v]]); } return this; }

    /** Reste sur la valeur courante pendant `duree` secondes. */
    pause(duree) { return this.tient(this.t + duree); }

    /** Va vers `vers` en `duree` secondes, sur une courbe. */
    va(vers, duree, courbe = 'douce') {
        const f = COURBES[courbe], de = this.v, n = Math.max(1, Math.round(duree / TICK));
        for (let i = 1; i <= n; i++) { const k = f(i / n); this.cles.push([arrondi(this.t + i * TICK), de.map((a, c) => a + (vers[c] - a) * k)]); }
        this.t = arrondi(this.t + n * TICK); this.v = [...vers];
        return this;
    }

    /**
     * Geste marqué vers `vers` : un petit recul (élan), le geste, un dépassement, la retombée sur la pose.
     * recul et depasse : fractions du trajet ; mettre 0 pour s'en passer.
     */
    elan(vers, duree, { recul = 0.12, depasse = 0.1 } = {}) {
        const de = this.v, d = vers.map((b, c) => b - de[c]);
        const pRecul = recul ? 0.22 : 0, pRetour = depasse ? 0.26 : 0, pGeste = 1 - pRecul - pRetour;
        if (recul) this.va(de.map((a, c) => a - d[c] * recul), duree * pRecul, 'vive');
        this.va(vers.map((b, c) => b + d[c] * depasse), duree * pGeste, 'douce');
        if (depasse) this.va(vers, duree * pRetour, 'douce');
        return this;
    }

    /** Oscillation amortie autour de la valeur courante : `amplitude` au départ, `tours` allers-retours, finit en place. */
    ressort(amplitude, duree, tours = 1.5) {
        const de = this.v, n = Math.max(2, Math.round(duree / TICK));
        for (let i = 1; i <= n; i++) {
            const u = i / n, k = Math.exp(-3.2 * u) * Math.sin(2 * Math.PI * tours * u) * (1 - u * u * u);
            this.cles.push([arrondi(this.t + i * TICK), de.map((a, c) => a + amplitude[c] * k)]);
        }
        this.t = arrondi(this.t + n * TICK);
        return this;
    }

    /** Va-et-vient régulier et doux autour de la valeur courante (respiration, flottement) : `tours` cycles en `duree`. */
    ondule(amplitude, duree, tours = 1) {
        const de = this.v, n = Math.max(2, Math.round(duree / TICK));
        for (let i = 1; i <= n; i++) {
            const k = (1 - Math.cos(2 * Math.PI * tours * (i / n))) / 2;
            this.cles.push([arrondi(this.t + i * TICK), de.map((a, c) => a + amplitude[c] * k)]);
        }
        this.t = arrondi(this.t + n * TICK);
        return this;
    }

    /** Dernière image clé à la fin de l'animation (longueur en secondes). */
    jusqua(longueur) { return this.tient(longueur); }
}

export const piste = (v) => new Piste(v);

/**
 * La même piste pour une pièce qui suit avec du retard : décalée de `retard` secondes et amplifiée de `gain`
 * autour de sa valeur de départ (une pièce légère au bout d'une autre balance un peu plus).
 */
export function suit(source, retard = 0.1, gain = 1, depart = null) {
    const base = source.cles[0][1], d0 = depart || base;
    const fin = source.cles[source.cles.length - 1][0];
    const cles = [[0, [...d0]]];
    for (const [t, v] of source.cles) {
        if (t === 0 || t + retard > fin + 1e-6) continue;
        cles.push([arrondi(t + retard), v.map((x, c) => d0[c] + (x - base[c]) * gain)]);
    }
    // la piste suivie finit au repos : la pièce qui suit aussi, à la fin de l'animation
    const dernier = source.cles[source.cles.length - 1][1];
    cles.push([fin, dernier.map((x, c) => d0[c] + (x - base[c]) * gain)]);
    return cles;
}

/**
 * Va-et-vient régulier pour une boucle, autour de `centre` (de centre - amplitude à centre + amplitude), décalé de
 * `retard` secondes : c'est à l'instant `retard` qu'il est au plus bas. Comme l'onde est périodique, une pièce qui
 * suit une autre avec du retard fait exactement la même onde plus tard, et la boucle se referme sans à-coup.
 */
export function onde(centre, amplitude, longueur, tours = 1, retard = 0) {
    const n = Math.round(longueur / TICK), cles = [];
    for (let i = 0; i <= n; i++) {
        const t = i * TICK, k = -Math.cos(2 * Math.PI * tours * (t - retard) / longueur);
        cles.push([arrondi(t), centre.map((a, c) => a + amplitude[c] * k)]);
    }
    return cles;
}

/** Valeur d'une liste de clés à l'instant t (en ligne droite entre deux clés). */
export function valeur(cles, t) {
    if (t <= cles[0][0]) return [...cles[0][1]];
    for (let i = 1; i < cles.length; i++) {
        const [t1, v1] = cles[i];
        if (t <= t1 + 1e-9) { const [t0, v0] = cles[i - 1], k = t1 > t0 ? (t - t0) / (t1 - t0) : 1; return v0.map((a, c) => a + (v1[c] - a) * k); }
    }
    return [...cles[cles.length - 1][1]];
}

/** Somme de plusieurs listes de clés, tick par tick : la première donne la pose, les suivantes des écarts autour de zéro. */
export function somme(longueur, ...listes) {
    const n = Math.round(longueur / TICK), out = [];
    for (let i = 0; i <= n; i++) {
        const t = arrondi(i * TICK), v = valeur(listes[0], t);
        for (const l of listes.slice(1)) valeur(l, t).forEach((x, c) => { v[c] += x; });
        out.push([t, v]);
    }
    return out;
}

/** Coupe une liste de clés à la longueur d'une boucle (ce qui dépasse est retiré, la dernière clé est posée à la fin). */
export function boucle(cles, longueur) {
    const out = cles.filter(([t]) => t <= longueur + 1e-6);
    const dernier = out[out.length - 1];
    if (dernier[0] < longueur - 1e-6) out.push([longueur, [...dernier[1]]]);
    return out;
}

// ---------------------------------------------------------------- boucles et traînes (compagnons)

/** Trace une boucle tick par tick : f(t) → [x, y, z], t de 0 à longueur (la dernière clé égale la première si f est périodique). */
export function trace(f, longueur) {
    const n = Math.round(longueur / TICK), out = [];
    for (let i = 0; i <= n; i++) out.push([arrondi(i * TICK), f(i * TICK)]);
    return out;
}

/** Valeur d'une boucle à l'instant t, pris modulo la longueur. */
export function enBoucle(cles, t, longueur) {
    return valeur(cles, ((t % longueur) + longueur) % longueur);
}

/** La même boucle décalée de `retard` secondes (une pièce qui fait le même geste un peu plus tard). */
export function decale(cles, longueur, retard, gain = 1) {
    return trace((t) => enBoucle(cles, t - retard, longueur).map((v) => v * gain), longueur);
}

/**
 * Traîne d'une pièce portée par une autre (oreille sur la tête, orange posée dessus) : quand le porteur tourne, la
 * pièce reste un peu en arrière puis le rattrape et le dépasse. Écart relatif = gain x (porteur il y a `retard` s
 * - porteur maintenant). `boucle` : la piste du porteur est une boucle (sinon elle tient sa première et sa dernière
 * valeur hors de ses bornes). axes : [1, 1, 1] par défaut, [1, 0, 1] pour ignorer un axe.
 */
export function traine(source, longueur, { retard = 0.1, gain = 0.6, boucle = true, axes = [1, 1, 1] } = {}) {
    const lire = (t) => (boucle ? enBoucle(source, t, longueur) : valeur(source, Math.max(0, Math.min(longueur, t))));
    return trace((t) => { const a = lire(t - retard), b = lire(t); return a.map((x, c) => gain * axes[c] * (x - b[c])); }, longueur);
}

/** Échelle qui garde le volume : s'étire en hauteur de k (1,05 = +5 %), s'amincit d'autant en largeur et profondeur. */
export const volume = (k) => { const w = 1 / Math.sqrt(k); return [w, k, w]; };
