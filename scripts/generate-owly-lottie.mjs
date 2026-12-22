#!/usr/bin/env node
/**
 * GhostKey Owly Lottie Animation Generator (Lottie v5.7.4, 60fps, 300x300)
 *
 * Single source of truth for Owly mascot character animations across:
 *   - Website (`website/public/lottie/owly_*.json`) via lottie-web
 *   - Android (`android/app/src/main/res/raw/owly_*.json`) via lottie-compose
 *
 * Character design: soft, expressive, Telegram-inspired vector mascot in GhostKey's
 * signature navy / cyan / warm-gold palette with true parent-child rigging,
 * squash & stretch, anticipation/overshoot easing, eye blinks, ear-tuft follow-through,
 * and scene-specific props.
 */

import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, "..");
const WEB_OUT = path.join(ROOT, "website", "public", "lottie");
const ANDROID_OUT = path.join(ROOT, "android", "app", "src", "main", "res", "raw");

const FPS = 60;
const W = 300;
const H = 300;

// ---------------------------------------------------------------------------
// Palette (GhostKey Guardian Identity, normalized 0..1 RGBA)
// ---------------------------------------------------------------------------
function hex(h) {
  const clean = h.replace("#", "");
  const r = parseInt(clean.slice(0, 2), 16) / 255;
  const g = parseInt(clean.slice(2, 4), 16) / 255;
  const b = parseInt(clean.slice(4, 6), 16) / 255;
  return [+r.toFixed(4), +g.toFixed(4), +b.toFixed(4), 1];
}

const C = {
  ink: hex("#061322"),
  navyDeep: hex("#0D2542"),
  navyBody: hex("#133860"),
  navyLight: hex("#1B4D7E"),
  wingMain: hex("#123A63"),
  wingCyan: hex("#24B4F6"),
  wingCyanBright: hex("#5CE1FF"),
  chestLight: hex("#F3F8FD"),
  chestMid: hex("#DCE9F5"),
  chestFeather: hex("#BFD4E8"),
  faceWhite: hex("#F7FBFF"),
  earBlue: hex("#1D5F99"),
  irisGold: hex("#FDBD1B"),
  irisAmber: hex("#F59E0B"),
  pupilDark: hex("#05101D"),
  white: hex("#FFFFFF"),
  beakTop: hex("#FDA819"),
  beakBottom: hex("#DF7D08"),
  footGold: hex("#FDA819"),
  footShade: hex("#E0830A"),
  cheekPink: hex("#FF8BA7"),
  cheekCyan: hex("#38BDF8"),
  haloCyan: hex("#24B4F6"),
  haloGreen: hex("#22C55E"),
  haloRed: hex("#EF4444"),
  haloGold: hex("#F59E0B"),
  haloPurple: hex("#818CF8"),
  shadow: hex("#020B16"),
  emerald: hex("#22C55E"),
  emeraldLight: hex("#4ADE80"),
  crimson: hex("#EF4444"),
  goldLight: hex("#FDE047"),
  slateGlass: hex("#0F2944"),
};

// ---------------------------------------------------------------------------
// Easing Curves (all x in [0,1] for 100% lottie-android & lottie-web safety)
// ---------------------------------------------------------------------------
const EASE = {
  inOut: { o: [0.42, 0], i: [0.58, 1] },
  out: { o: [0.16, 1], i: [0.3, 1] },
  in: { o: [0.7, 0], i: [0.84, 0] },
  overshoot: { o: [0.34, 1.42], i: [0.64, 1] },
  snappy: { o: [0.22, 1], i: [0.36, 1] },
  linear: { o: [0.33, 0.33], i: [0.67, 0.67] },
};

// ---------------------------------------------------------------------------
// Lottie Primitives
// ---------------------------------------------------------------------------
function stat(val) {
  return { a: 0, k: val };
}

function anim(keyframes) {
  // keyframes: Array<[t, val, ease?]>
  const k = keyframes.map((kf, idx) => {
    const [t, val, ease = EASE.inOut] = kf;
    const s = Array.isArray(val) ? val : [val];
    if (idx === keyframes.length - 1) {
      return { t, s };
    }
    const dim = s.length;
    const ox = Array(dim).fill(ease.o[0]);
    const oy = Array(dim).fill(ease.o[1]);
    const ix = Array(dim).fill(ease.i[0]);
    const iy = Array(dim).fill(ease.i[1]);
    return {
      t,
      s,
      o: { x: dim === 1 ? ox[0] : ox, y: dim === 1 ? oy[0] : oy },
      i: { x: dim === 1 ? ix[0] : ix, y: dim === 1 ? iy[0] : iy },
    };
  });
  return { a: 1, k };
}

function ks({
  p = [0, 0, 0],
  a = [0, 0, 0],
  s = [100, 100, 100],
  r = 0,
  o = 100,
} = {}) {
  return {
    o: typeof o === "object" && "a" in o ? o : stat(o),
    r: typeof r === "object" && "a" in r ? r : stat(r),
    p: typeof p === "object" && "a" in p ? p : stat(p),
    a: typeof a === "object" && "a" in a ? a : stat(a),
    s: typeof s === "object" && "a" in s ? s : stat(s),
  };
}

function trGroup({
  p = [0, 0],
  a = [0, 0],
  s = [100, 100],
  r = 0,
  o = 100,
} = {}) {
  return {
    ty: "tr",
    p: typeof p === "object" && "a" in p ? p : stat(p),
    a: typeof a === "object" && "a" in a ? a : stat(a),
    s: typeof s === "object" && "a" in s ? s : stat(s),
    r: typeof r === "object" && "a" in r ? r : stat(r),
    o: typeof o === "object" && "a" in o ? o : stat(o),
    sk: stat(0),
    sa: stat(0),
    nm: "Transform",
  };
}

function fill(color, opacity = 100, nm = "Fill") {
  return {
    ty: "fl",
    c: stat(color),
    o: typeof opacity === "object" && "a" in opacity ? opacity : stat(opacity),
    r: 1,
    bm: 0,
    nm,
  };
}

function stroke(color, width = 4, { opacity = 100, cap = 2, join = 2, dash = null, nm = "Stroke" } = {}) {
  const st = {
    ty: "st",
    c: stat(color),
    o: typeof opacity === "object" && "a" in opacity ? opacity : stat(opacity),
    w: typeof width === "object" && "a" in width ? width : stat(width),
    lc: cap, // 1=butt, 2=round, 3=square
    lj: join, // 1=miter, 2=round, 3=bevel
    ml: 4,
    bm: 0,
    nm,
  };
  if (dash) {
    st.d = dash.map((v, i) => ({
      n: i % 2 === 0 ? "d" : "g",
      nm: i % 2 === 0 ? "dash" : "gap",
      v: stat(v),
    }));
  }
  return st;
}

function trimPath(start = 0, end = 100, offset = 0, nm = "Trim") {
  return {
    ty: "tm",
    s: typeof start === "object" && "a" in start ? start : stat(start),
    e: typeof end === "object" && "a" in end ? end : stat(end),
    o: typeof offset === "object" && "a" in offset ? offset : stat(offset),
    m: 1,
    nm,
  };
}

function ellipse(w, h, p = [0, 0], nm = "Ellipse") {
  return {
    ty: "el",
    d: 1,
    s: stat([w, h]),
    p: stat(p),
    nm,
  };
}

function rect(w, h, r = 0, p = [0, 0], nm = "Rect") {
  return {
    ty: "rc",
    d: 1,
    s: stat([w, h]),
    p: stat(p),
    r: stat(r),
    nm,
  };
}

function polyPath(vertices, inTangents, outTangents, closed = true, nm = "Path") {
  return {
    ty: "sh",
    d: 1,
    ks: stat({
      c: closed,
      v: vertices,
      i: inTangents,
      o: outTangents,
    }),
    nm,
  };
}

function group(nm, items, tr = {}) {
  return {
    ty: "gr",
    nm,
    bm: 0,
    it: [...items, trGroup(tr)],
  };
}

function shapeLayer({ ind, nm, parent = null, transform = {}, shapes = [], ip = 0, op = 180 }) {
  const layer = {
    ddd: 0,
    ind,
    ty: 4,
    nm,
    sr: 1,
    ks: ks(transform),
    ao: 0,
    shapes,
    ip,
    op,
    st: 0,
    bm: 0,
  };
  if (parent !== null) layer.parent = parent;
  return layer;
}

function nullLayer({ ind, nm, parent = null, transform = {}, ip = 0, op = 180 }) {
  const layer = {
    ddd: 0,
    ind,
    ty: 3,
    nm,
    sr: 1,
    ks: ks(transform),
    ao: 0,
    ip,
    op,
    st: 0,
    bm: 0,
  };
  if (parent !== null) layer.parent = parent;
  return layer;
}

function makeComp(nm, layers, op = 180) {
  return {
    v: "5.7.4",
    fr: FPS,
    ip: 0,
    op,
    w: W,
    h: H,
    nm,
    ddd: 0,
    assets: [],
    layers,
  };
}

// ---------------------------------------------------------------------------
// Reusable Character Vector Shapes (Centered cleanly around local origin 0,0)
// ---------------------------------------------------------------------------

// Soft heart-shaped facial disc (Owly's iconic white mask)
function faceDiscShape() {
  return polyPath(
    [
      [0, -24],   // top center dip
      [34, -27],  // right upper brow curve
      [44, 0],    // right cheek
      [25, 25],   // right lower cheek
      [0, 31],    // bottom chin
      [-25, 25],  // left lower cheek
      [-44, 0],   // left cheek
      [-34, -27], // left upper brow curve
    ],
    [
      [-10, 0],
      [-13, -7],
      [0, -14],
      [11, -7],
      [10, 0],
      [-12, 5],
      [0, 14],
      [-12, 6],
    ],
    [
      [10, 0],
      [12, 6],
      [0, 14],
      [-12, 5],
      [-10, 0],
      [-11, -7],
      [0, -14],
      [13, -7],
    ],
    true,
    "FaceDisc"
  );
}

// Expressive ear tuft (left side; mirror X for right)
function earTuftShape(sign = -1) {
  const x = (v) => v * sign;
  return polyPath(
    [
      [x(0), 0],
      [x(22), -24],
      [x(26), -6],
      [x(8), 10],
    ],
    [
      [x(-6), 4],
      [x(-8), 4],
      [x(5), -9],
      [x(8), -4],
    ],
    [
      [x(6), -12],
      [x(8), -3],
      [x(-5), 8],
      [x(-6), 2],
    ],
    true,
    "EarTuft"
  );
}

// Expressive teardrop wing (pivoted at shoulder 0,0, extending down & outward)
function wingShapes(side = "left") {
  const s = side === "left" ? -1 : 1;
  const x = (v) => v * s;
  const outer = polyPath(
    [
      [x(0), 0],
      [x(26), 14],
      [x(32), 48],
      [x(14), 68],
      [x(-2), 46],
    ],
    [
      [x(-8), -6],
      [x(-10), -10],
      [x(5), -14],
      [x(12), -6],
      [x(4), 14],
    ],
    [
      [x(12), -4],
      [x(10), 12],
      [x(-4), 16],
      [x(-10), 4],
      [x(-4), -16],
    ],
    true,
    "WingOuter"
  );
  // Signature GhostKey cyan feather accent along outer edge
  const accent = polyPath(
    [
      [x(12), 14],
      [x(24), 34],
      [x(18), 54],
      [x(12), 40],
    ],
    [
      [x(-3), -4],
      [x(-2), -8],
      [x(4), -5],
      [x(3), 7],
    ],
    [
      [x(6), 4],
      [x(2), 10],
      [x(-4), 3],
      [x(-2), -10],
    ],
    true,
    "WingCyanAccent"
  );
  return [
    group("WingAccent", [accent, fill(C.wingCyan)]),
    group("WingBase", [outer, fill(C.wingMain), stroke(C.ink, 4.5)]),
  ];
}

// Soft diamond/rounded beak
function beakShapes() {
  const upper = polyPath(
    [
      [0, -7],
      [10, 2],
      [0, 9],
      [-10, 2],
    ],
    [
      [-4, 0],
      [-2, -4],
      [4, 0],
      [2, 3],
    ],
    [
      [4, 0],
      [2, 3],
      [-4, 0],
      [-2, -4],
    ],
    true,
    "BeakUpper"
  );
  const highlight = ellipse(6, 3.2, [-2.5, -1.5], "BeakHighlight");
  return [
    group("BeakHi", [highlight, fill(C.goldLight, 55)]),
    group("BeakBody", [upper, fill(C.beakTop), stroke(C.ink, 3.2)]),
  ];
}

// Cute 3-toe owl foot
function footShapes(side = "left") {
  const s = side === "left" ? -1 : 1;
  return [
    group("Foot", [
      ellipse(11, 15, [s * 7, 2], "ToeOuter"),
      ellipse(11, 16, [0, 3], "ToeMid"),
      ellipse(11, 15, [-s * 7, 2], "ToeInner"),
      fill(C.footGold),
      stroke(C.ink, 3.2),
    ]),
  ];
}

// Soft rounded tail feathers
function tailShapes() {
  return [
    group("Tail", [
      ellipse(16, 26, [-10, 4], "TailL"),
      ellipse(16, 26, [10, 4], "TailR"),
      ellipse(18, 30, [0, 8], "TailM"),
      fill(C.navyDeep),
      stroke(C.ink, 4),
    ]),
  ];
}

// Rounded torso with chest shield & cute feather scallops
function torsoShapes() {
  const bellyScallop = (cx, cy) =>
    polyPath(
      [
        [cx - 6, cy],
        [cx, cy + 5],
        [cx + 6, cy],
      ],
      [
        [0, 0],
        [-3, 0],
        [0, 0],
      ],
      [
        [0, 0],
        [3, 0],
        [0, 0],
      ],
      false,
      "Scallop"
    );

  return [
    group("ChestFeathers", [
      bellyScallop(-14, 10),
      bellyScallop(0, 14),
      bellyScallop(14, 10),
      bellyScallop(-7, 24),
      bellyScallop(7, 24),
      stroke(C.chestFeather, 3.2),
    ]),
    group("ChestShield", [
      ellipse(66, 72, [0, 10], "ChestEllipse"),
      fill(C.chestLight),
    ]),
    group("TorsoHighlight", [
      ellipse(26, 48, [-28, -4], "SideSheen"),
      fill(C.navyLight, 45),
    ]),
    group("TorsoBase", [
      ellipse(96, 104, [0, 0], "BodyEllipse"),
      fill(C.navyBody),
      stroke(C.ink, 5),
    ]),
  ];
}

// Standard open eye group (at local 0,0) with golden iris, dark pupil, 2 white catchlights
function openEyeShapes(pupilOffset = [0, 0]) {
  return [
    group("Catchlights", [
      ellipse(5.5, 5.5, [pupilOffset[0] - 4.2, pupilOffset[1] - 4.2], "GlintBig"),
      ellipse(2.6, 2.6, [pupilOffset[0] + 4.5, pupilOffset[1] + 3.5], "GlintSmall"),
      fill(C.white),
    ]),
    group("Pupil", [
      ellipse(13.5, 14.5, pupilOffset, "PupilCircle"),
      fill(C.pupilDark),
    ]),
    group("IrisRing", [
      ellipse(25, 25, [0, 0], "IrisOuter"),
      fill(C.irisGold),
      stroke(C.ink, 3.8),
    ]),
  ];
}

// Happy curved eye (^ ^) for VERIFIED / celebration
function happyEyeShapes() {
  const arc = polyPath(
    [
      [-11, 3],
      [0, -7],
      [11, 3],
    ],
    [
      [0, 0],
      [-5, 0],
      [0, 0],
    ],
    [
      [0, 0],
      [5, 0],
      [0, 0],
    ],
    false,
    "HappyArc"
  );
  return [group("HappyEye", [arc, stroke(C.ink, 4.8)])];
}

// Closed calm eye (u u) for blink / shy
function closedEyeShapes() {
  const arc = polyPath(
    [
      [-11, -1],
      [0, 6],
      [11, -1],
    ],
    [
      [0, 0],
      [-5, 0],
      [0, 0],
    ],
    [
      [0, 0],
      [5, 0],
      [0, 0],
    ],
    false,
    "ClosedArc"
  );
  return [group("ClosedEye", [arc, stroke(C.ink, 4.2)])];
}

// 4-point sparkle star shape
function sparkleStar(r = 10, color = C.wingCyanBright) {
  const inner = r * 0.28;
  return group("Sparkle", [
    polyPath(
      [
        [0, -r],
        [inner, -inner],
        [r, 0],
        [inner, inner],
        [0, r],
        [-inner, inner],
        [-r, 0],
        [-inner, -inner],
      ],
      Array(8).fill([0, 0]),
      Array(8).fill([0, 0]),
      true,
      "Star4"
    ),
    fill(color),
  ]);
}

// ---------------------------------------------------------------------------
// Base Rig Builder — Builds a full expressive Owly character with customizable
// animation tracks and optional foreground/background prop layers.
// ---------------------------------------------------------------------------
function buildOwlyScene({
  name,
  op = 180,
  haloColor = C.haloCyan,
  haloScale = stat([100, 100, 100]),
  haloOpacity = stat(16),
  bodyPos = stat([150, 178, 0]),
  bodyScale = stat([100, 100, 100]),
  bodyRot = stat(0),
  shadowScale = stat([100, 100, 100]),
  shadowOpacity = stat(22),
  headRot = stat(0),
  headPos = stat([0, -56, 0]),
  earLeftRot = stat(0),
  earRightRot = stat(0),
  wingLeftRot = stat(8),
  wingLeftPos = stat([-42, -26, 0]),
  wingRightRot = stat(-8),
  wingRightPos = stat([42, -26, 0]),
  wingsInFrontOfHead = false,
  tailRot = stat(0),
  eyeMode = "open", // "open" | "happy" | "blink"
  blinkScaleY = null, // optional custom blink scale animation for open eyes
  pupilPos = stat([0, 0, 0]),
  browLeft = null, // { rot, pos, show }
  browRight = null,
  showCheeks = false,
  cheekColor = C.cheekPink,
  cheekOpacity = stat(42),
  beakScale = stat([100, 100, 100]),
  extraFrontLayers = [], // layers rendered IN FRONT of Owly (ind >= 50)
  extraBackLayers = [],  // layers rendered BEHIND Owly (ind >= 80)
}) {
  // Layer IDs (fixed rig hierarchy)
  const ID_BODY = 10;
  const ID_HEAD = 11;
  const ID_EAR_L = 12;
  const ID_EAR_R = 13;
  const ID_EYE_L = 14;
  const ID_EYE_R = 15;
  const ID_PUPIL_L = 16;
  const ID_PUPIL_R = 17;
  const ID_BEAK = 18;
  const ID_CHEEKS = 19;
  const ID_BROW_L = 20;
  const ID_BROW_R = 21;
  const ID_WING_L = 22;
  const ID_WING_R = 23;
  const ID_FOOT_L = 24;
  const ID_FOOT_R = 25;
  const ID_TAIL = 26;
  const ID_SHADOW = 27;
  const ID_HALO = 28;

  // Natural double-blink scale curve for open eyes (if not overridden)
  const defaultBlink = anim([
    [0, [100, 100, 100]],
    [62, [100, 100, 100]],
    [66, [106, 8, 100], EASE.snappy],
    [71, [100, 100, 100], EASE.overshoot],
    [142, [100, 100, 100]],
    [146, [106, 8, 100], EASE.snappy],
    [150, [100, 100, 100], EASE.overshoot],
    [154, [106, 8, 100], EASE.snappy],
    [159, [100, 100, 100], EASE.overshoot],
    [op, [100, 100, 100]],
  ]);

  const eyeScale = eyeMode === "open" ? (blinkScaleY || defaultBlink) : stat([100, 100, 100]);

  const makeEyeLayers = () => {
    if (eyeMode === "happy") {
      return [
        shapeLayer({
          ind: ID_EYE_L,
          nm: "EyeLeftHappy",
          parent: ID_HEAD,
          transform: { p: [-20, -2, 0] },
          shapes: happyEyeShapes(),
          op,
        }),
        shapeLayer({
          ind: ID_EYE_R,
          nm: "EyeRightHappy",
          parent: ID_HEAD,
          transform: { p: [20, -2, 0] },
          shapes: happyEyeShapes(),
          op,
        }),
      ];
    }
    if (eyeMode === "closed") {
      return [
        shapeLayer({
          ind: ID_EYE_L,
          nm: "EyeLeftClosed",
          parent: ID_HEAD,
          transform: { p: [-20, -1, 0] },
          shapes: closedEyeShapes(),
          op,
        }),
        shapeLayer({
          ind: ID_EYE_R,
          nm: "EyeRightClosed",
          parent: ID_HEAD,
          transform: { p: [20, -1, 0] },
          shapes: closedEyeShapes(),
          op,
        }),
      ];
    }
    // Open eyes with separate moving pupils for life!
    return [
      shapeLayer({
        ind: ID_PUPIL_L,
        nm: "PupilLeft",
        parent: ID_EYE_L,
        transform: { p: pupilPos },
        shapes: [
          group("CatchL", [
            ellipse(5.4, 5.4, [-4.2, -4.2], "GlintBig"),
            ellipse(2.5, 2.5, [4.2, 3.6], "GlintSm"),
            fill(C.white),
          ]),
          group("PupilL", [ellipse(13.5, 14.5, [0, 0], "Pupil"), fill(C.pupilDark)]),
        ],
        op,
      }),
      shapeLayer({
        ind: ID_PUPIL_R,
        nm: "PupilRight",
        parent: ID_EYE_R,
        transform: { p: pupilPos },
        shapes: [
          group("CatchR", [
            ellipse(5.4, 5.4, [-4.2, -4.2], "GlintBig"),
            ellipse(2.5, 2.5, [4.2, 3.6], "GlintSm"),
            fill(C.white),
          ]),
          group("PupilR", [ellipse(13.5, 14.5, [0, 0], "Pupil"), fill(C.pupilDark)]),
        ],
        op,
      }),
      shapeLayer({
        ind: ID_EYE_L,
        nm: "EyeLeft",
        parent: ID_HEAD,
        transform: { p: [-20, -2, 0], s: eyeScale },
        shapes: [
          group("IrisL", [
            ellipse(26, 26, [0, 0], "Iris"),
            fill(C.irisGold),
            stroke(C.ink, 3.8),
          ]),
        ],
        op,
      }),
      shapeLayer({
        ind: ID_EYE_R,
        nm: "EyeRight",
        parent: ID_HEAD,
        transform: { p: [20, -2, 0], s: eyeScale },
        shapes: [
          group("IrisR", [
            ellipse(26, 26, [0, 0], "Iris"),
            fill(C.irisGold),
            stroke(C.ink, 3.8),
          ]),
        ],
        op,
      }),
    ];
  };

  const browLayers = [];
  if (browLeft) {
    browLayers.push(
      shapeLayer({
        ind: ID_BROW_L,
        nm: "BrowLeft",
        parent: ID_HEAD,
        transform: { p: browLeft.pos || [-20, -18, 0], r: browLeft.rot ?? 0 },
        shapes: [
          group("BrowL", [
            rect(26, 6, 3, [0, 0]),
            fill(C.navyDeep),
            stroke(C.ink, 2.2),
          ]),
        ],
        op,
      })
    );
  }
  if (browRight) {
    browLayers.push(
      shapeLayer({
        ind: ID_BROW_R,
        nm: "BrowRight",
        parent: ID_HEAD,
        transform: { p: browRight.pos || [20, -18, 0], r: browRight.rot ?? 0 },
        shapes: [
          group("BrowR", [
            rect(26, 6, 3, [0, 0]),
            fill(C.navyDeep),
            stroke(C.ink, 2.2),
          ]),
        ],
        op,
      })
    );
  }

  const cheekLayer = showCheeks
    ? [
        shapeLayer({
          ind: ID_CHEEKS,
          nm: "Cheeks",
          parent: ID_HEAD,
          transform: { p: [0, 12, 0], o: cheekOpacity },
          shapes: [
            group("Cheeks", [
              ellipse(14, 8, [-30, 0], "CheekL"),
              ellipse(14, 8, [30, 0], "CheekR"),
              fill(cheekColor),
            ]),
          ],
          op,
        }),
      ]
    : [];

  const wingLeftLayer = shapeLayer({
    ind: ID_WING_L,
    nm: "WingLeft",
    parent: ID_BODY,
    transform: { p: wingLeftPos, r: wingLeftRot },
    shapes: wingShapes("left"),
    op,
  });

  const wingRightLayer = shapeLayer({
    ind: ID_WING_R,
    nm: "WingRight",
    parent: ID_BODY,
    transform: { p: wingRightPos, r: wingRightRot },
    shapes: wingShapes("right"),
    op,
  });

  const headAndFaceLayers = [
    ...browLayers,
    shapeLayer({
      ind: ID_BEAK,
      nm: "Beak",
      parent: ID_HEAD,
      transform: { p: [0, 12, 0], s: beakScale },
      shapes: beakShapes(),
      op,
    }),
    ...makeEyeLayers(),
    ...cheekLayer,
    shapeLayer({
      ind: ID_HEAD,
      nm: "Head",
      parent: ID_BODY,
      transform: { p: headPos, r: headRot },
      shapes: [
        group("FaceDisc", [faceDiscShape(), fill(C.faceWhite)]),
        group("HeadHighlight", [
          ellipse(30, 16, [-18, -32], "CrownSheen"),
          fill(C.navyLight, 50),
        ]),
        group("HeadBase", [
          ellipse(106, 92, [0, -2], "HeadOval"),
          fill(C.navyBody),
          stroke(C.ink, 5),
        ]),
      ],
      op,
    }),
    shapeLayer({
      ind: ID_EAR_L,
      nm: "EarLeft",
      parent: ID_HEAD,
      transform: { p: [-34, -34, 0], r: earLeftRot },
      shapes: [
        group("EarInnerL", [earTuftShape(-1), fill(C.earBlue), stroke(C.ink, 4.2)]),
      ],
      op,
    }),
    shapeLayer({
      ind: ID_EAR_R,
      nm: "EarRight",
      parent: ID_HEAD,
      transform: { p: [34, -34, 0], r: earRightRot },
      shapes: [
        group("EarInnerR", [earTuftShape(1), fill(C.earBlue), stroke(C.ink, 4.2)]),
      ],
      op,
    }),
  ];

  // Assemble layers from FRONT (index 0) to BACK (last index)
  const layers = [
    ...extraFrontLayers,
    ...(wingsInFrontOfHead ? [wingLeftLayer, wingRightLayer] : []),
    ...headAndFaceLayers,
    ...(!wingsInFrontOfHead ? [wingLeftLayer, wingRightLayer] : []),
    shapeLayer({
      ind: ID_FOOT_L,
      nm: "FootLeft",
      parent: ID_BODY,
      transform: { p: [-22, 48, 0] },
      shapes: footShapes("left"),
      op,
    }),
    shapeLayer({
      ind: ID_FOOT_R,
      nm: "FootRight",
      parent: ID_BODY,
      transform: { p: [22, 48, 0] },
      shapes: footShapes("right"),
      op,
    }),
    shapeLayer({
      ind: ID_BODY,
      nm: "Body",
      transform: { p: bodyPos, s: bodyScale, r: bodyRot },
      shapes: torsoShapes(),
      op,
    }),
    shapeLayer({
      ind: ID_TAIL,
      nm: "Tail",
      parent: ID_BODY,
      transform: { p: [0, 44, 0], r: tailRot },
      shapes: tailShapes(),
      op,
    }),
    ...extraBackLayers,
    shapeLayer({
      ind: ID_SHADOW,
      nm: "ContactShadow",
      transform: { p: [150, 244, 0], s: shadowScale, o: shadowOpacity },
      shapes: [group("Shadow", [ellipse(116, 22, [0, 0]), fill(C.shadow)])],
      op,
    }),
    shapeLayer({
      ind: ID_HALO,
      nm: "AmbientHalo",
      transform: { p: [150, 152, 0], s: haloScale, o: haloOpacity },
      shapes: [group("Halo", [ellipse(214, 214, [0, 0]), fill(haloColor)])],
      op,
    }),
  ];

  return makeComp(name, layers, op);
}

// ===========================================================================
// SCENE 1: WAVING — Joyful welcome hop + enthusiastic wing wave + sparkles
// ===========================================================================
function buildWaving() {
  const op = 180;
  return buildOwlyScene({
    name: "owly_waving",
    op,
    haloColor: C.haloCyan,
    haloScale: anim([
      [0, [100, 100, 100]],
      [90, [106, 106, 100]],
      [op, [100, 100, 100]],
    ]),
    haloOpacity: stat(16),
    // Cheerful little bounce + gentle breathing
    bodyPos: anim([
      [0, [150, 180, 0]],
      [14, [150, 185, 0], EASE.inOut], // anticipation squash
      [30, [150, 162, 0], EASE.out],   // happy hop
      [48, [150, 182, 0], EASE.in],    // land
      [60, [150, 179, 0], EASE.overshoot],
      [120, [150, 176, 0], EASE.inOut],
      [op, [150, 180, 0], EASE.inOut],
    ]),
    bodyScale: anim([
      [0, [100, 100, 100]],
      [14, [106, 92, 100], EASE.inOut],
      [30, [94, 108, 100], EASE.out],
      [48, [105, 94, 100], EASE.inOut],
      [62, [100, 100, 100], EASE.overshoot],
      [120, [102, 98, 100]],
      [op, [100, 100, 100]],
    ]),
    shadowScale: anim([
      [0, [100, 100, 100]],
      [14, [106, 106, 100]],
      [30, [78, 78, 100]],
      [48, [104, 104, 100]],
      [62, [100, 100, 100]],
      [op, [100, 100, 100]],
    ]),
    // Friendly head tilt
    headRot: anim([
      [0, 0],
      [28, -7, EASE.overshoot],
      [78, -5],
      [118, 4, EASE.inOut],
      [op, 0],
    ]),
    // Ear tufts follow-through
    earLeftRot: anim([
      [0, 0],
      [34, -10, EASE.overshoot],
      [82, -4],
      [124, 6],
      [op, 0],
    ]),
    earRightRot: anim([
      [0, 0],
      [34, 10, EASE.overshoot],
      [82, 4],
      [124, -6],
      [op, 0],
    ]),
    // Right wing waves enthusiastically 3 times!
    wingRightRot: anim([
      [0, -10],
      [18, -118, EASE.overshoot],
      [34, -84, EASE.inOut],
      [50, -124, EASE.inOut],
      [66, -86, EASE.inOut],
      [82, -122, EASE.inOut],
      [104, -10, EASE.snappy],
      [op, -10],
    ]),
    wingLeftRot: anim([
      [0, 10],
      [30, 22, EASE.out],
      [55, 8],
      [op, 10],
    ]),
    tailRot: anim([
      [0, 0],
      [32, 8],
      [64, -6],
      [120, 4],
      [op, 0],
    ]),
    showCheeks: true,
    cheekColor: C.cheekPink,
    cheekOpacity: stat(38),
    extraFrontLayers: [
      shapeLayer({
        ind: 50,
        nm: "SparkleTopRight",
        transform: {
          p: [232, 68, 0],
          s: anim([
            [0, [0, 0, 100]],
            [24, [115, 115, 100], EASE.overshoot],
            [52, [80, 80, 100]],
            [78, [120, 120, 100], EASE.overshoot],
            [106, [0, 0, 100], EASE.in],
            [op, [0, 0, 100]],
          ]),
          r: anim([
            [0, 0],
            [106, 90],
            [op, 90],
          ]),
        },
        shapes: [sparkleStar(11, C.wingCyanBright)],
        op,
      }),
      shapeLayer({
        ind: 51,
        nm: "SparkleSmallGold",
        transform: {
          p: [248, 104, 0],
          s: anim([
            [0, [0, 0, 100]],
            [32, [0, 0, 100]],
            [52, [105, 105, 100], EASE.overshoot],
            [86, [0, 0, 100], EASE.in],
            [op, [0, 0, 100]],
          ]),
        },
        shapes: [sparkleStar(7, C.irisGold)],
        op,
      }),
    ],
  });
}

// ===========================================================================
// SCENE 2: CURIOUS — Head tilts, darting curious pupils, magnifying glass
// ===========================================================================
function buildCurious() {
  const op = 180;
  return buildOwlyScene({
    name: "owly_curious",
    op,
    haloColor: C.haloCyan,
    haloOpacity: stat(14),
    bodyPos: anim([
      [0, [144, 180, 0]],
      [60, [144, 177, 0]],
      [120, [144, 181, 0]],
      [op, [144, 180, 0]],
    ]),
    headRot: anim([
      [0, -4],
      [42, 11, EASE.overshoot],
      [96, 9],
      [138, -8, EASE.overshoot],
      [op, -4],
    ]),
    earLeftRot: anim([
      [0, 0],
      [46, 12, EASE.overshoot],
      [142, -9],
      [op, 0],
    ]),
    earRightRot: anim([
      [0, 0],
      [46, -8],
      [142, 12, EASE.overshoot],
      [op, 0],
    ]),
    pupilPos: anim([
      [0, [2, 0, 0]],
      [35, [5, -1, 0], EASE.snappy],
      [90, [5, 2, 0]],
      [125, [-4, -1, 0], EASE.snappy],
      [op, [2, 0, 0]],
    ]),
    browRight: {
      pos: anim([
        [0, [20, -21, 0]],
        [40, [20, -24, 0]],
        [120, [20, -20, 0]],
        [op, [20, -21, 0]],
      ]),
      rot: anim([
        [0, -6],
        [40, -14],
        [120, -4],
        [op, -6],
      ]),
    },
    wingRightRot: anim([
      [0, -56],
      [50, -68, EASE.inOut],
      [120, -52, EASE.inOut],
      [op, -56],
    ]),
    wingLeftRot: anim([
      [0, 12],
      [90, 18],
      [op, 12],
    ]),
    extraFrontLayers: [
      // Floating magnifying glass held near right wing
      shapeLayer({
        ind: 50,
        nm: "MagnifyingGlass",
        transform: {
          p: anim([
            [0, [218, 146, 0]],
            [50, [224, 134, 0], EASE.inOut],
            [115, [212, 148, 0], EASE.inOut],
            [op, [218, 146, 0]],
          ]),
          r: anim([
            [0, -12],
            [50, 6, EASE.inOut],
            [115, -18, EASE.inOut],
            [op, -12],
          ]),
        },
        shapes: [
          group("GlassGlint", [
            ellipse(10, 5, [-6, -7]),
            fill(C.white, 70),
          ], { r: -30 }),
          group("GlassLens", [
            ellipse(38, 38, [0, 0]),
            fill(C.wingCyan, 28),
            stroke(C.wingCyan, 5),
          ]),
          group("GlassRim", [
            ellipse(44, 44, [0, 0]),
            stroke(C.ink, 3),
          ]),
          group("GlassHandle", [
            rect(9, 26, 4.5, [0, 32]),
            fill(C.beakTop),
            stroke(C.ink, 3.2),
          ], { r: -28, p: [10, 10] }),
        ],
        op,
      }),
      // Small floating "?" dot/sparkle
      shapeLayer({
        ind: 51,
        nm: "CuriousSparkle",
        transform: {
          p: anim([
            [0, [228, 78, 0]],
            [90, [232, 68, 0]],
            [op, [228, 78, 0]],
          ]),
          s: anim([
            [0, [85, 85, 100]],
            [45, [115, 115, 100], EASE.overshoot],
            [90, [90, 90, 100]],
            [135, [115, 115, 100], EASE.overshoot],
            [op, [85, 85, 100]],
          ]),
        },
        shapes: [sparkleStar(9, C.irisGold)],
        op,
      }),
    ],
  });
}

// ===========================================================================
// SCENE 3: SHY_PIN — Wings cover eyes shyly, then one wing peeks slightly!
// ===========================================================================
function buildShyPin() {
  const op = 180;
  return buildOwlyScene({
    name: "owly_shy_pin",
    op,
    haloColor: C.haloCyan,
    haloOpacity: stat(14),
    wingsInFrontOfHead: true,
    bodyPos: anim([
      [0, [150, 182, 0]],
      [60, [150, 185, 0]],
      [115, [150, 181, 0]],
      [op, [150, 182, 0]],
    ]),
    bodyScale: anim([
      [0, [100, 100, 100]],
      [60, [103, 97, 100]],
      [115, [99, 101, 100]],
      [op, [100, 100, 100]],
    ]),
    headRot: anim([
      [0, 0],
      [45, -4],
      [96, 6, EASE.inOut], // slight tilt during peek
      [135, -3],
      [op, 0],
    ]),
    earLeftRot: anim([
      [0, -14],
      [96, -6],
      [op, -14],
    ]),
    earRightRot: anim([
      [0, 14],
      [96, 6],
      [op, 14],
    ]),
    // Eyes peek toward right when wing dips slightly
    pupilPos: anim([
      [0, [0, 0, 0]],
      [80, [4, 2, 0]],
      [120, [0, 0, 0]],
      [op, [0, 0, 0]],
    ]),
    // Both wings raised inward covering both eyes, right wing dips to peek then hides back!
    wingLeftPos: stat([-34, -46, 0]),
    wingLeftRot: anim([
      [0, 126],
      [48, 130],
      [96, 124],
      [op, 126],
    ]),
    wingRightPos: stat([34, -46, 0]),
    wingRightRot: anim([
      [0, -126],
      [70, -126],
      [92, -92, EASE.overshoot], // cute peek!
      [112, -92],
      [130, -130, EASE.snappy],  // quickly hides again!
      [op, -126],
    ]),
    showCheeks: true,
    cheekColor: C.cheekPink,
    cheekOpacity: anim([
      [0, 48],
      [95, 68],
      [135, 50],
      [op, 48],
    ]),
    extraFrontLayers: [
      // Tiny privacy shield sparkle above head
      shapeLayer({
        ind: 50,
        nm: "ShySparkle",
        transform: {
          p: [212, 74, 0],
          s: anim([
            [0, [0, 0, 100]],
            [82, [0, 0, 100]],
            [98, [110, 110, 100], EASE.overshoot],
            [125, [0, 0, 100]],
            [op, [0, 0, 100]],
          ]),
        },
        shapes: [sparkleStar(8, C.cheekPink)],
        op,
      }),
    ],
  });
}

// ===========================================================================
// SCENE 4: KEYGEN — Focused Owly forging a rotating golden PGP key + orbit
// ===========================================================================
function buildKeygen() {
  const op = 180;
  return buildOwlyScene({
    name: "owly_keygen",
    op,
    haloColor: C.haloCyan,
    haloScale: anim([
      [0, [98, 98, 100]],
      [90, [108, 108, 100]],
      [op, [98, 98, 100]],
    ]),
    haloOpacity: stat(18),
    bodyPos: anim([
      [0, [150, 184, 0]],
      [45, [150, 180, 0]],
      [90, [150, 184, 0]],
      [135, [150, 180, 0]],
      [op, [150, 184, 0]],
    ]),
    headRot: anim([
      [0, -3],
      [90, 3],
      [op, -3],
    ]),
    pupilPos: anim([
      [0, [0, 3, 0]],
      [90, [0, 1, 0]],
      [op, [0, 3, 0]],
    ]),
    wingLeftRot: anim([
      [0, 38],
      [45, 54],
      [90, 38],
      [135, 54],
      [op, 38],
    ]),
    wingRightRot: anim([
      [0, -38],
      [45, -54],
      [90, -38],
      [135, -54],
      [op, -38],
    ]),
    extraFrontLayers: [
      // Floating Golden PGP Key in front of Owly's chest
      shapeLayer({
        ind: 50,
        nm: "GoldenPGPKey",
        transform: {
          p: anim([
            [0, [150, 198, 0]],
            [45, [150, 190, 0]],
            [90, [150, 198, 0]],
            [135, [150, 190, 0]],
            [op, [150, 198, 0]],
          ]),
          r: anim([
            [0, -14],
            [45, 14],
            [90, -14],
            [135, 14],
            [op, -14],
          ]),
        },
        shapes: [
          group("KeyTeeth", [
            rect(8, 10, 2, [22, 6]),
            rect(8, 7, 2, [12, 5]),
            fill(C.irisGold),
            stroke(C.ink, 2.8),
          ]),
          group("KeyShaft", [
            rect(34, 8, 4, [12, 0]),
            fill(C.irisGold),
            stroke(C.ink, 2.8),
          ]),
          group("KeyBowHole", [
            ellipse(8, 8, [-14, 0]),
            fill(C.navyDeep),
          ]),
          group("KeyBow", [
            ellipse(24, 24, [-14, 0]),
            fill(C.irisGold),
            stroke(C.ink, 3.2),
          ]),
        ],
        op,
      }),
      // Two orbiting cipher sparkles
      shapeLayer({
        ind: 51,
        nm: "CipherSparkL",
        transform: {
          p: anim([
            [0, [68, 112, 0]],
            [90, [74, 94, 0]],
            [op, [68, 112, 0]],
          ]),
          s: anim([
            [0, [60, 60, 100]],
            [45, [120, 120, 100], EASE.overshoot],
            [90, [60, 60, 100]],
            [135, [115, 115, 100], EASE.overshoot],
            [op, [60, 60, 100]],
          ]),
        },
        shapes: [sparkleStar(9, C.wingCyanBright)],
        op,
      }),
      shapeLayer({
        ind: 52,
        nm: "CipherSparkR",
        transform: {
          p: anim([
            [0, [232, 106, 0]],
            [90, [226, 122, 0]],
            [op, [232, 106, 0]],
          ]),
          s: anim([
            [0, [115, 115, 100]],
            [45, [55, 55, 100]],
            [90, [120, 120, 100], EASE.overshoot],
            [135, [55, 55, 100]],
            [op, [115, 115, 100]],
          ]),
        },
        shapes: [sparkleStar(8, C.irisGold)],
        op,
      }),
    ],
    extraBackLayers: [
      // Rotating dashed crypto orbit ring behind Owly
      shapeLayer({
        ind: 80,
        nm: "KeygenOrbitRing",
        transform: {
          p: [150, 152, 0],
          r: anim([
            [0, 0, EASE.linear],
            [op, 360],
          ]),
        },
        shapes: [
          group("Orbit", [
            ellipse(228, 228, [0, 0]),
            stroke(C.wingCyan, 3, { opacity: 55, dash: [12, 12] }),
          ]),
        ],
        op,
      }),
    ],
  });
}

// ===========================================================================
// SCENE 5: VERIFIED — Joyful jump with happy ^ ^ eyes + green check shield
// ===========================================================================
function buildVerified() {
  const op = 180;
  return buildOwlyScene({
    name: "owly_verified",
    op,
    haloColor: C.haloGreen,
    haloScale: anim([
      [0, [96, 96, 100]],
      [40, [108, 108, 100], EASE.overshoot],
      [op, [96, 96, 100]],
    ]),
    haloOpacity: stat(18),
    eyeMode: "happy",
    showCheeks: true,
    cheekColor: C.cheekPink,
    cheekOpacity: stat(46),
    bodyPos: anim([
      [0, [150, 182, 0]],
      [16, [150, 188, 0]],
      [36, [150, 160, 0], EASE.out],
      [56, [150, 182, 0], EASE.in],
      [72, [150, 178, 0], EASE.overshoot],
      [126, [150, 175, 0]],
      [op, [150, 182, 0]],
    ]),
    bodyScale: anim([
      [0, [100, 100, 100]],
      [16, [108, 90, 100]],
      [36, [93, 108, 100]],
      [56, [106, 94, 100]],
      [72, [100, 100, 100], EASE.overshoot],
      [op, [100, 100, 100]],
    ]),
    shadowScale: anim([
      [0, [100, 100, 100]],
      [36, [74, 74, 100]],
      [56, [104, 104, 100]],
      [op, [100, 100, 100]],
    ]),
    wingLeftRot: anim([
      [0, 22],
      [36, 128, EASE.overshoot],
      [76, 112],
      [126, 26],
      [op, 22],
    ]),
    wingRightRot: anim([
      [0, -22],
      [36, -128, EASE.overshoot],
      [76, -112],
      [126, -26],
      [op, -22],
    ]),
    headRot: anim([
      [0, 0],
      [36, -5],
      [90, 4],
      [op, 0],
    ]),
    extraFrontLayers: [
      // Pop-in Emerald Verified Badge with animated Trim-Path checkmark
      shapeLayer({
        ind: 50,
        nm: "VerifiedBadge",
        transform: {
          p: [218, 198, 0],
          s: anim([
            [0, [88, 88, 100]],
            [24, [112, 112, 100], EASE.overshoot],
            [44, [100, 100, 100]],
            [135, [104, 104, 100]],
            [op, [88, 88, 100]],
          ]),
        },
        shapes: [
          group("CheckMark", [
            polyPath(
              [
                [-11, 1],
                [-2, 10],
                [13, -9],
              ],
              [[0, 0], [0, 0], [0, 0]],
              [[0, 0], [0, 0], [0, 0]],
              false,
              "CheckPath"
            ),
            stroke(C.white, 5.5),
            trimPath(
              0,
              anim([
                [0, 100],
                [14, 0],
                [38, 100, EASE.snappy],
                [op, 100],
              ])
            ),
          ]),
          group("BadgeCircle", [
            ellipse(50, 50, [0, 0]),
            fill(C.emerald),
            stroke(C.ink, 4),
          ]),
        ],
        op,
      }),
      shapeLayer({
        ind: 51,
        nm: "CelebrateSpark1",
        transform: {
          p: [76, 68, 0],
          s: anim([
            [0, [0, 0, 100]],
            [26, [120, 120, 100], EASE.overshoot],
            [72, [0, 0, 100]],
            [op, [0, 0, 100]],
          ]),
        },
        shapes: [sparkleStar(11, C.emeraldLight)],
        op,
      }),
      shapeLayer({
        ind: 52,
        nm: "CelebrateSpark2",
        transform: {
          p: [232, 74, 0],
          s: anim([
            [0, [0, 0, 100]],
            [38, [110, 110, 100], EASE.overshoot],
            [86, [0, 0, 100]],
            [op, [0, 0, 100]],
          ]),
        },
        shapes: [sparkleStar(9, C.irisGold)],
        op,
      }),
    ],
  });
}

// ===========================================================================
// SCENE 6: LOCKED — Determined guardian posture, brows, glowing padlock
// ===========================================================================
function buildLocked() {
  const op = 180;
  return buildOwlyScene({
    name: "owly_locked",
    op,
    haloColor: C.haloRed,
    haloOpacity: anim([
      [0, 14],
      [90, 22],
      [op, 14],
    ]),
    bodyPos: anim([
      [0, [150, 182, 0]],
      [90, [150, 179, 0]],
      [op, [150, 182, 0]],
    ]),
    browLeft: { pos: [-20, -16, 0], rot: 14 },
    browRight: { pos: [20, -16, 0], rot: -14 },
    wingLeftRot: anim([
      [0, 24],
      [90, 28],
      [op, 24],
    ]),
    wingRightRot: anim([
      [0, -24],
      [90, -28],
      [op, -24],
    ]),
    extraFrontLayers: [
      // Padlock badge in front of chest with subtle firm rattle
      shapeLayer({
        ind: 50,
        nm: "PadlockProp",
        transform: {
          p: [150, 206, 0],
          r: anim([
            [0, 0],
            [68, 0],
            [74, -8, EASE.snappy],
            [80, 8, EASE.snappy],
            [86, -5, EASE.snappy],
            [92, 0, EASE.snappy],
            [op, 0],
          ]),
        },
        shapes: [
          group("Keyhole", [
            ellipse(6.5, 6.5, [0, 3]),
            rect(3.5, 8, 1.5, [0, 8]),
            fill(C.ink),
          ]),
          group("LockBody", [
            rect(40, 32, 8, [0, 6]),
            fill(C.irisGold),
            stroke(C.ink, 3.8),
          ]),
          group("LockShackle", [
            polyPath(
              [
                [-11, -10],
                [-11, -21],
                [0, -27],
                [11, -21],
                [11, -10],
              ],
              [
                [0, 0],
                [0, 6],
                [-7, 0],
                [0, -6],
                [0, 0],
              ],
              [
                [0, -6],
                [0, -6],
                [7, 0],
                [0, 6],
                [0, 0],
              ],
              false,
              "Shackle"
            ),
            stroke(C.chestMid, 5.5),
          ]),
        ],
        op,
      }),
    ],
  });
}

// ===========================================================================
// SCENE 7 (Website Feature): TOR_STEALTH — Stealth cyber visor + Onion rings
// ===========================================================================
function buildTorStealth() {
  const op = 180;
  return buildOwlyScene({
    name: "owly_tor_stealth",
    op,
    haloColor: C.haloPurple,
    haloOpacity: stat(18),
    bodyPos: anim([
      [0, [150, 178, 0]],
      [90, [150, 168, 0]],
      [op, [150, 178, 0]],
    ]),
    shadowScale: anim([
      [0, [94, 94, 100]],
      [90, [78, 78, 100]],
      [op, [94, 94, 100]],
    ]),
    wingLeftRot: anim([
      [0, 18],
      [90, 34],
      [op, 18],
    ]),
    wingRightRot: anim([
      [0, -18],
      [90, -34],
      [op, -18],
    ]),
    extraFrontLayers: [
      // Sleek cyan-tinted stealth visor over Owly's eyes (parented to Head = 11)
      shapeLayer({
        ind: 50,
        nm: "StealthVisor",
        parent: 11,
        transform: { p: [0, -2, 0] },
        shapes: [
          group("VisorGlint", [
            rect(14, 18, 4, [-22, 0]),
            fill(C.wingCyanBright, 55),
          ], {
            p: anim([
              [0, [-20, 0]],
              [70, [48, 0], EASE.inOut],
              [op, [48, 0]],
            ]),
            r: 18,
          }),
          group("VisorGlass", [
            rect(82, 26, 13, [0, 0]),
            fill(C.slateGlass, 82),
            stroke(C.wingCyan, 3.6),
          ]),
        ],
        op,
      }),
    ],
    extraBackLayers: [
      // Expanding concentric onion-routing rings
      shapeLayer({
        ind: 80,
        nm: "OnionRing1",
        transform: {
          p: [150, 152, 0],
          s: anim([
            [0, [65, 65, 100]],
            [op, [125, 125, 100], EASE.out],
          ]),
          o: anim([
            [0, 65],
            [140, 20],
            [op, 0],
          ]),
        },
        shapes: [
          group("Ring1", [
            ellipse(210, 210, [0, 0]),
            stroke(C.haloPurple, 3.2, { dash: [16, 10] }),
          ]),
        ],
        op,
      }),
      shapeLayer({
        ind: 81,
        nm: "OnionRing2",
        transform: {
          p: [150, 152, 0],
          s: anim([
            [0, [95, 95, 100]],
            [90, [125, 125, 100], EASE.out],
            [91, [65, 65, 100]],
            [op, [95, 95, 100], EASE.out],
          ]),
          o: anim([
            [0, 35],
            [88, 0],
            [92, 60],
            [op, 35],
          ]),
        },
        shapes: [
          group("Ring2", [
            ellipse(210, 210, [0, 0]),
            stroke(C.wingCyan, 2.8),
          ]),
        ],
        op,
      }),
    ],
  });
}

// ===========================================================================
// SCENE 8 (Website Feature): MESH_RADAR — Off-grid wireless mesh waves
// ===========================================================================
function buildMeshRadar() {
  const op = 180;
  const waveArc = (r) =>
    polyPath(
      [
        [r * 0.72, -r * 0.68],
        [r, 0],
        [r * 0.72, r * 0.68],
      ],
      [
        [0, 0],
        [0, -r * 0.4],
        [0, 0],
      ],
      [
        [0, 0],
        [0, r * 0.4],
        [0, 0],
      ],
      false,
      "WaveArc"
    );

  return buildOwlyScene({
    name: "owly_mesh_radar",
    op,
    haloColor: C.haloCyan,
    haloOpacity: stat(14),
    bodyPos: anim([
      [0, [136, 180, 0]],
      [90, [136, 176, 0]],
      [op, [136, 180, 0]],
    ]),
    headRot: anim([
      [0, 4],
      [90, -4],
      [op, 4],
    ]),
    wingRightRot: anim([
      [0, -44],
      [45, -62],
      [90, -44],
      [135, -62],
      [op, -44],
    ]),
    extraFrontLayers: [
      shapeLayer({
        ind: 50,
        nm: "MeshWave1",
        transform: {
          p: [204, 118, 0],
          o: anim([
            [0, 20],
            [30, 95],
            [90, 20],
            [120, 95],
            [op, 20],
          ]),
        },
        shapes: [group("W1", [waveArc(22), stroke(C.wingCyan, 4.5)])],
        op,
      }),
      shapeLayer({
        ind: 51,
        nm: "MeshWave2",
        transform: {
          p: [204, 118, 0],
          o: anim([
            [0, 15],
            [45, 85],
            [105, 15],
            [135, 85],
            [op, 15],
          ]),
        },
        shapes: [group("W2", [waveArc(40), stroke(C.wingCyanBright, 4)])],
        op,
      }),
      shapeLayer({
        ind: 52,
        nm: "MeshWave3",
        transform: {
          p: [204, 118, 0],
          o: anim([
            [0, 10],
            [60, 75],
            [120, 10],
            [150, 75],
            [op, 10],
          ]),
        },
        shapes: [group("W3", [waveArc(58), stroke(C.irisGold, 3.5)])],
        op,
      }),
    ],
  });
}

// ===========================================================================
// SCENE 9 (Website Feature): RAM_GHOST — Ephemeral vanishing envelope in RAM
// ===========================================================================
function buildRamGhost() {
  const op = 180;
  return buildOwlyScene({
    name: "owly_ram_ghost",
    op,
    haloColor: C.haloCyan,
    haloOpacity: stat(15),
    bodyPos: anim([
      [0, [144, 182, 0]],
      [90, [144, 176, 0]],
      [op, [144, 182, 0]],
    ]),
    headRot: anim([
      [0, 3],
      [60, -5],
      [120, 4],
      [op, 3],
    ]),
    wingRightRot: anim([
      [0, -48],
      [60, -76, EASE.overshoot],
      [120, -48],
      [op, -48],
    ]),
    extraFrontLayers: [
      // Ephemeral encrypted message envelope that floats up and vanishes cleanly!
      shapeLayer({
        ind: 50,
        nm: "VanishingEnvelope",
        transform: {
          p: anim([
            [0, [218, 154, 0]],
            [90, [224, 114, 0], EASE.inOut],
            [135, [228, 94, 0], EASE.out],
            [136, [218, 154, 0]],
            [op, [218, 154, 0]],
          ]),
          s: anim([
            [0, [85, 85, 100]],
            [25, [105, 105, 100], EASE.overshoot],
            [95, [100, 100, 100]],
            [135, [40, 40, 100], EASE.in],
            [136, [0, 0, 100]],
            [op, [85, 85, 100]],
          ]),
          o: anim([
            [0, 0],
            [22, 100],
            [95, 100],
            [134, 0],
            [op, 0],
          ]),
          r: anim([
            [0, -8],
            [90, 8],
            [135, 16],
            [op, -8],
          ]),
        },
        shapes: [
          group("EnvFlap", [
            polyPath(
              [
                [-20, -12],
                [0, 2],
                [20, -12],
              ],
              [[0, 0], [0, 0], [0, 0]],
              [[0, 0], [0, 0], [0, 0]],
              false,
              "Flap"
            ),
            stroke(C.ink, 3.2),
          ]),
          group("EnvBody", [
            rect(44, 30, 6, [0, 0]),
            fill(C.wingCyanBright),
            stroke(C.ink, 3.2),
          ]),
        ],
        op,
      }),
      // Puff sparkles when message vanishes from RAM
      shapeLayer({
        ind: 51,
        nm: "VanishSpark",
        transform: {
          p: [230, 88, 0],
          s: anim([
            [0, [0, 0, 100]],
            [122, [0, 0, 100]],
            [138, [120, 120, 100], EASE.overshoot],
            [168, [0, 0, 100]],
            [op, [0, 0, 100]],
          ]),
        },
        shapes: [sparkleStar(11, C.wingCyanBright)],
        op,
      }),
    ],
  });
}

// ---------------------------------------------------------------------------
// Write Outputs
// ---------------------------------------------------------------------------
fs.mkdirSync(WEB_OUT, { recursive: true });
fs.mkdirSync(ANDROID_OUT, { recursive: true });

const CORE_SCENES = [
  ["owly_waving.json", buildWaving()],
  ["owly_curious.json", buildCurious()],
  ["owly_shy_pin.json", buildShyPin()],
  ["owly_keygen.json", buildKeygen()],
  ["owly_verified.json", buildVerified()],
  ["owly_locked.json", buildLocked()],
];

const WEB_ONLY_SCENES = [
  ["owly_tor_stealth.json", buildTorStealth()],
  ["owly_mesh_radar.json", buildMeshRadar()],
  ["owly_ram_ghost.json", buildRamGhost()],
];

for (const [filename, data] of CORE_SCENES) {
  const json = JSON.stringify(data);
  fs.writeFileSync(path.join(WEB_OUT, filename), json);
  fs.writeFileSync(path.join(ANDROID_OUT, filename), json);
  console.log(`CORE  ${filename.padEnd(24)} ${(json.length / 1024).toFixed(1)} KB  -> web + android`);
}

for (const [filename, data] of WEB_ONLY_SCENES) {
  const json = JSON.stringify(data);
  fs.writeFileSync(path.join(WEB_OUT, filename), json);
  console.log(`WEB   ${filename.padEnd(24)} ${(json.length / 1024).toFixed(1)} KB  -> web only`);
}
