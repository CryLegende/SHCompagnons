// Capybara : placide, une orange posée sur la tête. Au clic il lance son orange en l'air et la rattrape sur sa tête.
// Animations faites à la main avec les courbes (_courbes.mjs, 29 novembre 2026), hors passe automatique (auto: false) :
//   repos  : il respire, regarde à droite puis à gauche, s'assoupit, se réveille en sursaut (oreilles qui frémissent,
//            pattes avant qui tressaillent) ; oreilles, orange et feuille suivent la tête en retard.
//   marche : brasse dans l'air, une poussée par cycle ; le corps monte, s'étire, redescend ; l'orange ballotte.
//   clic   : il se ramasse, lance son orange en sautant, la suit des yeux, la rattrape (choc), puis se dandine.
// Modèle de référence du style (voir STYLE.md).
import { mirrored, mirroredBone, mirroredKeys } from '../bbkit.mjs';
import { COMMUN, visage } from './_style.mjs';
import { piste, onde, somme, trace, decale, traine, volume } from './_courbes.mjs';

const Z = [0, 0, 0], UN = [1, 1, 1];

const patteAvD = { parent: 'root', pivot: [2.3, 2.8, -0.9] };
const patteArD = { parent: 'root', pivot: [2.3, 2.8, 4.2] };
const oreilleD = { parent: 'tete', pivot: [2.9, 10.9, -2.7] };
const patte = { name: 'patteAvD', bone: 'patteAvD', seed: 'patte', from: [1.3, 0, -1.9], to: [3.3, 2.9, 0.1], faces: { all: ['FF', 'FF', 'FF', 'tt'], up: 'F', down: 't' } };
const patteAr = { ...patte, name: 'patteArD', bone: 'patteArD', from: [1.3, 0, 3.2], to: [3.3, 2.9, 5.2] };
const oreille = { name: 'oreilleD', bone: 'oreilleD', from: [2.0, 10.7, -3.4], to: [3.8, 12.5, -2.1], faces: { all: 'F', north: ['FFFF', 'FiiF', 'FiiF', 'FiiF'], up: 'f' } };
const flanc = ['ffffffff', 'ffffffff', 'ffffffff', 'ffffffff', 'ffffffff', 'ffffffff', 'fwwwwwwf', 'wwwwwwww'];

// ---------------------------------------------------------------- repos (6 s)
function repos() {
    const L = 6;
    const ventre = onde([1.01, 1.02, 1], [0.01, 0.02, 0], L, 2, 0);
    // le corps penche un peu quand il s'assoupit, se redresse au réveil ; il se balance doucement d'un côté à l'autre
    const corpsRot = somme(L,
        piste(Z).tient(3.7).va([-2.5, 0, 0], 0.9, 'douce').tient(4.7).va([1, 0, 0], 0.25, 'vive').va(Z, 0.5, 'douce').jusqua(L).cles,
        onde(Z, [0, 0, 1.2], L, 1, 1.0));
    // la tête : regarde à droite, dérive, regarde à gauche, s'assoupit, sursaute ; plus la respiration, en retard
    const regard = piste(Z).tient(0.6).elan([4, 14, 3], 0.7, { recul: 0.1, depasse: 0.12 }).tient(1.9)
        .va([2, 11, 2], 0.6, 'douce').tient(2.6).elan([0, -10, -2], 0.8, { recul: 0.08, depasse: 0.1 }).tient(3.6)
        .va([-10, -5, 0], 0.9, 'douce').tient(4.7).va([4, 0, 0], 0.2, 'vive').va(Z, 0.55, 'douce').jusqua(L);
    const tete = somme(L, regard.cles, onde(Z, [1.5, 0, 0], L, 2, 0.15));
    const teteMonde = somme(L, tete, corpsRot);
    // oreilles : traîne de la tête + frémissement au sursaut (la gauche deux ticks après la droite)
    const fremit = (debut) => piste(Z).tient(debut).va([0, 0, -30], 0.1, 'vive').va(Z, 0.15, 'douce').ressort([0, 0, -10], 0.45, 1.5).jusqua(L).cles;
    const traineOreille = traine(teteMonde, L, { retard: 0.1, gain: 0.8 });
    const oreilleD = somme(L, fremit(4.75), traineOreille);
    const oreilleG = somme(L, mirroredKeys({ rotation: fremit(4.85) }).rotation, traineOreille);
    // orange posée sur la tête : penche en retard quand la tête bouge ; la feuille suit l'orange, encore plus tard
    const orange = traine(teteMonde, L, { retard: 0.12, gain: 0.7, axes: [1, 0, 1] });
    const feuille = traine(somme(L, teteMonde, orange), L, { retard: 0.08, gain: 1.3 });
    // pattes qui pendent : balancier lent, chaque patte à son rythme ; les pattes avant tressaillent au sursaut
    const sursaut = piste(Z).tient(4.72).va([14, 0, 0], 0.1, 'vive').va(Z, 0.2, 'douce').ressort([-5, 0, 0], 0.4, 1).jusqua(L).cles;
    const balancier = (retard) => onde(Z, [6, 0, 0], L, 2, retard);
    return {
        length: L,
        bones: {
            ventre: { scale: ventre },
            corps: { rotation: corpsRot },
            tete: { rotation: tete },
            oreilleD: { rotation: oreilleD },
            oreilleG: { rotation: oreilleG },
            orange: { rotation: orange },
            feuille: { rotation: feuille },
            patteAvD: { rotation: somme(L, balancier(0), sursaut) },
            patteArG: { rotation: balancier(0.2) },
            patteAvG: { rotation: somme(L, balancier(1.5), sursaut) },
            patteArD: { rotation: balancier(1.7) },
        },
    };
}

// ---------------------------------------------------------------- marche en brasse : une poussée par cycle
// Moins cher que la nage en diagonale : le corps ne monte qu'une fois par cycle et tout ce qu'il porte bouge aux
// mêmes instants (une pièce paie une pose à chaque instant où sa courbe change, pas à chaque couche ajoutée).
// Seules l'orange et la feuille gardent leur retard. L : durée du cycle ; poussee : part du cycle pour la poussée.
function brasse(L = 1.0, poussee = 0.32) {
    const A = 30, P = poussee * L, R = L - P;
    const temps = (de, vers, courbeAller = 'vive', courbeRetour = 'douce') => piste(de).va(vers, P, courbeAller).va(de, R, courbeRetour).jusqua(L).cles;
    // pattes : poussée vers l'arrière toutes ensemble, retour lent vers l'avant ; les pattes arrière un tick après
    const coup = piste([A, 0, 0]).va([-A, 0, 0], P, 'douce').va([A, 0, 0], R, 'douce').jusqua(L).cles;
    const corpsRot = temps([-7, 0, 0], [-3, 0, 0]);
    const corpsPos = temps([0, -0.3, 0], [0, 0.5, 0]);
    const ventre = temps(volume(0.97), volume(1.04));
    const tete = temps([5, 0, 0], [2, 0, 0]);
    const oreille = temps([10, 0, 0], [22, 0, 0]);
    const teteMonde = somme(L, corpsRot, tete);
    const orange = traine(teteMonde, L, { retard: 0.1, gain: 1.2, axes: [1, 0, 1] });
    return {
        length: L,
        bones: {
            corps: { rotation: corpsRot, position: corpsPos },
            ventre: { scale: ventre },
            tete: { rotation: tete },
            oreilleD: { rotation: oreille },
            oreilleG: { rotation: oreille },
            orange: { rotation: orange },
            patteAvD: { rotation: coup },
            patteAvG: { rotation: coup },
            patteArD: { rotation: decale(coup, L, 0.05) },
            patteArG: { rotation: decale(coup, L, 0.05) },
        },
    };
}

// ---------------------------------------------------------------- clic (1,8 s) : il lance son orange et la rattrape
function clic() {
    const L = 1.8;
    // le compagnon entier : se ramasse, saute au lancer, retombe ; petit choc quand l'orange retombe
    const saut = piste(Z).va([0, -0.6, 0], 0.2, 'douce').va([0, 1.2, 0], 0.12, 'vive').va(Z, 0.3, 'douce')
        .tient(0.98).va([0, -0.5, 0], 0.07, 'lourde').va(Z, 0.2, 'douce').jusqua(L).cles;
    const ventre = piste(UN).va([1.06, 0.9, 1.06], 0.2, 'douce').va(volume(1.08), 0.1, 'vive').va(UN, 0.25, 'douce')
        .tient(0.98).va([1.05, 0.92, 1.05], 0.07, 'lourde').va(UN, 0.1, 'vive').ressort([0.02, -0.03, 0.02], 0.35, 1.5).jusqua(L).cles;
    // la tête : baisse (élan), se relève d'un coup, suit l'orange des yeux, plonge au choc, puis se dandine
    const tete = piste(Z).va([-12, 0, 0], 0.2, 'douce').va([26, 0, 0], 0.15, 'vive').va([30, 0, 0], 0.3, 'douce')
        .va([12, 0, 0], 0.3, 'lourde').va([-8, 0, 0], 0.1, 'vive').va([2, 0, 0], 0.15, 'douce').va(Z, 0.05, 'douce')
        .ressort([0, 0, 9], 0.5, 2).jusqua(L).cles;
    // l'orange : vole (monte en ralentissant, retombe en accélérant), tourne sur elle-même, vacille en retombant
    const orangePos = piste(Z).tient(0.3).va([0, 7.6, 0], 0.35, 'vive').va(Z, 0.35, 'lourde').jusqua(L).cles;
    const orangeRot = somme(L,
        piste(Z).tient(0.3).va([360, 0, 0], 0.7, 'lineaire').ressort([-20, 0, 8], 0.45, 1.5).jusqua(L).cles,
        traine(tete, L, { retard: 0.1, gain: 0.7, boucle: false, axes: [1, 0, 1] }));
    const feuille = traine(somme(L, tete, orangeRot), L, { retard: 0.06, gain: 1.3, boucle: false });
    // oreilles : se dressent au lancer, restent dressées pendant le vol, retombent après la prise ; traîne de la tête
    const dresse = (d) => piste(Z).tient(0.3 + d).va([0, 0, -30], 0.1, 'vive').tient(1.0 + d).va(Z, 0.2, 'douce')
        .ressort([0, 0, -8], 0.4, 1.5).jusqua(L).cles;
    const traineOreille = traine(tete, L, { retard: 0.1, gain: 0.9, boucle: false });
    // pattes : rentrées pendant l'élan, poussée au saut, petit coup au choc ; les pattes arrière un tick après
    const pousse = piste(Z).va([10, 0, 0], 0.2, 'douce').va([-22, 0, 0], 0.12, 'vive').va(Z, 0.4, 'douce')
        .tient(0.98).va([8, 0, 0], 0.08, 'vive').va(Z, 0.3, 'douce').jusqua(L).cles;
    const arriere = decale(pousse, L, 0.05, 0.8);
    return {
        length: L,
        loop: false,
        bones: {
            root: { position: saut },
            ventre: { scale: ventre },
            tete: { rotation: tete },
            orange: { position: orangePos, rotation: orangeRot },
            feuille: { rotation: feuille },
            oreilleD: { rotation: somme(L, dresse(0), traineOreille) },
            oreilleG: { rotation: somme(L, mirroredKeys({ rotation: dresse(0.05) }).rotation, traineOreille) },
            patteAvD: { rotation: pousse },
            patteAvG: { rotation: pousse },
            patteArD: { rotation: arriere },
            patteArG: { rotation: arriere },
        },
    };
}

export default {
    name: 'capybara',
    title: 'Capybara',
    palette: {
        ...COMMUN,
        f: '#d39a5c', F: '#b57f47', w: '#ebc48f', t: '#7d5231', i: '#8b5a3a',
        m: '#efcf9f', n: { c: '#5e3d2b' }, d: { c: '#8a5c3c' },
        o: '#ff9f1c', y: '#ffc95c', g: '#74cc47', G: '#4b9a2f',
    },
    bones: {
        root: { pivot: [0, 0, 0] },
        corps: { parent: 'root', pivot: [0, 2.8, 1.7] },
        ventre: { parent: 'corps', pivot: [0, 2.4, 1.7] },
        tete: { parent: 'corps', pivot: [0, 6.5, -1.8] },
        oreilleD, oreilleG: mirroredBone(oreilleD),
        orange: { parent: 'tete', pivot: [0, 11.2, -5] },
        feuille: { parent: 'orange', pivot: [0, 13.95, -5] },
        patteAvD, patteAvG: mirroredBone(patteAvD),
        patteArD, patteArG: mirroredBone(patteArD),
    },
    cubes: [
        {
            name: 'ventre', bone: 'ventre', bord: 'haut', from: [-3.25, 2.4, -2], to: [3.25, 8, 5.5],
            faces: { all: 'f', east: flanc, west: flanc, south: ['ffffffff', 'ffffffff', 'ffffffff', 'fffFFfff', 'fffFFfff', 'ffffffff', 'fwwwwwwf', 'wwwwwwww'], down: 'w' },
        },
        { name: 'tete', bone: 'tete', from: [-3.5, 5, -8.2], to: [3.5, 11.2, -1.4], faces: { all: 'f', north: visage('f'), down: 'w' } },
        {
            name: 'museau', bone: 'tete', from: [-2.3, 5.3, -9.3], to: [2.3, 8.5, -8.0],
            faces: {
                all: 'm',
                north: ['mmnnnnmm', 'mmnnnnmm', 'mmmnnmmm', 'mmmmmmmm', 'mmmddmmm', 'mmmmmmmm', 'mmmmmmmm', 'mmmmmmmm'],
                up: ['mmnnnnmm', 'mmnnnnmm', 'mmmmmmmm', 'mmmmmmmm', 'mmmmmmmm', 'mmmmmmmm', 'mmmmmmmm', 'mmmmmmmm'],
            },
        },
        oreille, mirrored(oreille, 'oreilleG', 'oreilleG'),
        {
            name: 'orange', bone: 'orange', from: [-1.6, 11.2, -6.6], to: [1.6, 14, -3.4],
            faces: {
                all: ['oyyooooo', 'oyoooooo', 'oooooooo', 'oooooooo', 'oooooooo', 'oooooooo', 'oooooooo', 'oooooooo'],
                up: ['oooooooo', 'oyyooooo', 'oyoooooo', 'oooGGooo', 'oooGGooo', 'oooooooo', 'oooooooo', 'oooooooo'],
                down: 'o',
            },
        },
        { name: 'feuille', bone: 'feuille', bord: false, from: [0, 13.9, -5.5], to: [2, 14.3, -4.4], rot: [0, -25, 24], pivot: [0, 13.95, -5], faces: { all: 'G', up: ['gG', 'gg'] } },
        patte, mirrored(patte, 'patteAvG', 'patteAvG'),
        patteAr, mirrored(patteAr, 'patteArG', 'patteArG'),
    ],
    animations: { idle: { ...repos(), auto: false }, walk: { ...brasse(), auto: false }, interact: { ...clic(), auto: false } },
};
