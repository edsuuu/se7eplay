const RADIUS = 45;
const WALL = 48;
const EDGE = 49;
const SIZE = EDGE * 2 + 1;
const DOME_BASE = RADIUS - 6;
const DOME_CENTER = WALL - 0.6 * DOME_BASE;
const DOME_RADIUS = Math.hypot(DOME_BASE, WALL - DOME_CENTER);
const HEIGHT = Math.floor(DOME_CENTER + DOME_RADIUS) + 3;

const FONT = {
    A: ['.XX.', 'X..X', 'XXXX', 'X..X', 'X..X'],
    I: ['XXX', '.X.', '.X.', '.X.', 'XXX'],
    J: ['..X', '..X', '..X', 'X.X', '.X.'],
    L: ['X..', 'X..', 'X..', 'X..', 'XXX'],
    M: ['X...X', 'XX.XX', 'X.X.X', 'X...X', 'X...X'],
    N: ['X..X', 'XX.X', 'X.XX', 'X..X', 'X..X'],
    O: ['.XX.', 'X..X', 'X..X', 'X..X', '.XX.'],
    P: ['XXX.', 'X..X', 'XXX.', 'X...', 'X...'],
    R: ['XXX.', 'X..X', 'XXX.', 'X.X.', 'X..X'],
    S: ['.XXX', 'X...', '.XX.', '...X', 'XXX.'],
    T: ['XXX', '.X.', '.X.', '.X.', '.X.'],
    V: ['X...X', 'X...X', 'X...X', '.X.X.', '..X..'],
};

const ICONS = {
    PVP: ['..........DD.', '.........DDD.', '........DDD..', '.......DDD...', '....G.DDD....', '....GGDD.....', '.....GG......', '....B.GG.....', '...B.........', '..B..........', '.GG..........', '.G...........'],
    MINA: ['..DDDDD..', '.D..B..D.', 'D...B...D', '....B....', '....B....', '....B....', '....B....'],
    LOJA: ['DD.....DD', 'DDD...DDD', 'DDDDDDDDD', '.DDDDDDD.', '.DDDDDDD.', '.DDDDDDD.', '.DDDDDDD.'],
    PORTAIS: ['..EEEEE..', '.EKKKKKE.', 'EKKKKKKKE', 'EKKKKKKKE', 'EKKKKKKKE', '.EKKKKKE.', '..EEEEE..'],
};

const ICON_BLOCKS = { D: 'diamond', E: 'emerald', G: 'gold', B: 'planks', K: 'coal' };

const GATES = [
    { title: 'MINA', dx: 0, dz: -1, frame: 'quartz' },
    { title: 'PVP', dx: 1, dz: 0, frame: 'quartz' },
    { title: 'LOJA', dx: 0, dz: 1, frame: 'gold' },
    { title: 'PORTAIS', dx: -1, dz: 0, frame: 'lapis' },
];

const TREES = [[24, 24], [-24, 24], [24, -24], [-24, -24], [33, 12], [-33, 12], [33, -12], [-33, -12], [12, 33], [-12, 33], [12, -33], [-12, -33]];

export class SpawnWorld {
    static EDGE = EDGE;
    static SIZE = SIZE;
    static HEIGHT = HEIGHT;

    constructor(catalog) {
        this.catalog = catalog;
        this.cells = new Uint8Array(SIZE * SIZE * HEIGHT);
        this.stairs = [];
        this.buildColiseum();
        this.plantTrees();
        GATES.forEach((gate) => this.buildGate(gate));
        this.buildHouse(-22, 12);
        this.buildTemple();
        this.buildDome();
    }

    index(x, y, z) {
        return ((y * SIZE) + z + EDGE) * SIZE + x + EDGE;
    }

    inside(x, y, z) {
        return Math.abs(x) <= EDGE && Math.abs(z) <= EDGE && y >= 0 && y < HEIGHT;
    }

    get(x, y, z) {
        return this.inside(x, y, z) ? this.cells[this.index(x, y, z)] : 0;
    }

    set(x, y, z, name) {
        if (this.inside(x, y, z)) {
            this.cells[this.index(x, y, z)] = this.catalog.id(name);
        }
    }

    fill(x1, y1, z1, x2, y2, z2, name) {
        for (let y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
            for (let z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                for (let x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
                    this.set(x, y, z, name);
                }
            }
        }
    }

    stair(x, y, z, name, dx, dz) {
        this.set(x, y, z, 'air');
        this.stairs.push({ x, y, z, block: this.catalog.id(name), dx, dz });
    }

    modulo(value, divisor) {
        return ((value % divisor) + divisor) % divisor;
    }

    buildColiseum() {
        for (let x = -EDGE; x <= EDGE; x++) {
            for (let z = -EDGE; z <= EDGE; z++) {
                const distance = Math.hypot(x, z);
                const far = Math.max(Math.abs(x), Math.abs(z));
                const near = Math.min(Math.abs(x), Math.abs(z));

                this.buildWall(x, z, distance, far, near);
                this.set(x, 0, z, this.floorAt(distance, far, near));
            }
        }
    }

    buildWall(x, z, distance, far, near) {
        if (near <= 21) {
            const isFacade = (far >= RADIUS && far <= RADIUS + 2) || (near >= 19 && distance >= RADIUS - 0.5 && far <= RADIUS + 2);

            if (isFacade) {
                this.fill(x, 1, z, x, WALL, z, near % 4 === 0 ? 'lamp' : 'pillar');
            }

            return;
        }

        const stripe = this.modulo(Math.round(Math.atan2(z, x) * RADIUS), 4) === 0 ? 'lamp' : 'pillar';

        for (let y = 1; y <= WALL; y++) {
            const lean = y > 38 ? (y - 38) * 0.6 : 0;

            if (distance >= RADIUS - lean && (distance < RADIUS + 2.5 - lean || (y > 38 && far <= RADIUS + 2))) {
                this.set(x, y, z, stripe);
            }
        }
    }

    floorAt(distance, far, near) {
        if (distance >= RADIUS || (near <= 21 && far >= RADIUS - 1)) {
            return 'quartz';
        }

        if (distance < 13) {
            return 'stone_bricks';
        }

        if (distance < 14) {
            return 'nether_bricks';
        }

        if (distance < 15) {
            return 'lamp';
        }

        return near >= 9 && distance >= 17 && distance < RADIUS - 4 ? 'grass' : 'quartz';
    }

    plantTrees() {
        TREES.forEach(([x, z], order) => {
            const height = 5 + (order * 7) % 3;
            const leaf = order % 3 === 1 ? 'leaves_light' : 'leaves';

            for (let y = height - 2; y <= height + 2; y++) {
                const reach = y > height ? 1.5 : 2.6;

                for (let dx = -3; dx <= 3; dx++) {
                    for (let dz = -3; dz <= 3; dz++) {
                        const isTrimmed = Math.abs(dx) === Math.abs(dz) && (dx * 3 + dz * 5 + y) % 3 === 0;

                        if (Math.hypot(dx, dz) <= reach && ! isTrimmed) {
                            this.set(x + dx, y, z + dz, leaf);
                        }
                    }
                }
            }

            this.fill(x, 1, z, x, height, z, 'log');
        });
    }

    buildGate({ title, dx, dz, frame }) {
        const rx = -dz;
        const rz = dx;
        const at = (step, side) => [dx * step + rx * side, dz * step + rz * side];

        for (let step = 14; step <= RADIUS - 19; step++) {
            for (let side = -5; side <= 5; side++) {
                const [x, z] = at(step, side);

                this.set(x, 0, z, ['stone_bricks', 'stone_bricks', 'stone_bricks', 'nether_bricks', 'lamp', 'quartz'][Math.abs(side)]);

                if (Math.abs(side) === 3) {
                    this.set(x, 1, z, 'nether_bricks');
                }
            }
        }

        [-5, 5].forEach((side) => [RADIUS - 21, RADIUS - 20].forEach((step) => {
            const [x, z] = at(step, side);
            this.set(x, 1, z, 'chest');
        }));

        for (let rise = 1; rise <= 15; rise++) {
            for (let side = -2; side <= 2; side++) {
                const [x, z] = at(RADIUS - 19 + rise, side);

                if (Math.abs(side) === 2) {
                    this.fill(x, 1, z, x, rise + 1, z, 'nether_bricks');
                    continue;
                }

                if (rise > 1) {
                    this.fill(x, 1, z, x, rise - 1, z, 'stone_bricks');
                }

                this.stair(x, rise, z, 'stone_bricks', dx, dz);
            }
        }

        for (let step = RADIUS - 3; step <= RADIUS - 2; step++) {
            for (let side = -2; side <= 2; side++) {
                const [x, z] = at(step, side);
                const isRail = Math.abs(side) === 2;
                this.fill(x, 1, z, x, isRail ? 16 : 15, z, isRail ? 'nether_bricks' : 'stone_bricks');
            }
        }

        this.buildPortal(title, dx * (RADIUS - 1), 15, dz * (RADIUS - 1), dx, dz, frame);
    }

    inOctagon(across, up) {
        return Math.abs(across) <= 5 && up >= 0 && up <= 10 && Math.abs(across) + Math.abs(up - 5) <= 8;
    }

    touchesOctagon(across, up, wanted) {
        return [[-1, 0], [1, 0], [0, -1], [0, 1]].some(([a, b]) => this.inOctagon(across + a, up + b) === wanted);
    }

    buildPortal(title, cx, base, cz, dx, dz, frame) {
        const ux = -dz;
        const uz = dx;

        for (let across = -6; across <= 6; across++) {
            this.fill(cx + across * ux, 1, cz + across * uz, cx + across * ux, base - 1, cz + across * uz, 'quartz');

            for (let up = -1; up <= 11; up++) {
                const position = [cx + across * ux, base + up, cz + across * uz];

                if (this.inOctagon(across, up)) {
                    this.set(...position, this.touchesOctagon(across, up, false) ? frame : 'water');
                } else if (this.touchesOctagon(across, up, true)) {
                    this.set(...position, title === 'MINA' ? 'quartz' : 'glowstone');
                }
            }
        }

        const bottom = base + 13;
        const width = [...title].reduce((total, letter) => total + FONT[letter][0].length + 1, -1);
        const half = Math.min(Math.floor(width / 2) + 2, 17);

        this.fill(cx - ux * (half + 1), bottom - 1, cz - uz * (half + 1), cx + ux * (half + 1), bottom + 7, cz + uz * (half + 1), 'lamp');
        this.fill(cx - ux * half, bottom, cz - uz * half, cx + ux * half, bottom + 6, cz + uz * half, 'red_wool');
        this.writeTitle(title, width, cx - dx, bottom + 1, cz - dz, ux, uz);
        this.drawIcon(ICONS[title], cx, bottom + 9, cz, ux, uz);
    }

    writeTitle(title, width, cx, y, cz, ux, uz) {
        let offset = -Math.floor(width / 2);

        [...title].forEach((letter) => {
            FONT[letter].forEach((row, line) => [...row].forEach((dot, column) => {
                if (dot === 'X') {
                    this.set(cx + ux * (offset + column), y + 4 - line, cz + uz * (offset + column), 'gold');
                }
            }));
            offset += FONT[letter][0].length + 1;
        });
    }

    drawIcon(rows, cx, y, cz, ux, uz) {
        const start = -Math.floor(rows[0].length / 2);

        rows.forEach((row, line) => [...row].forEach((dot, column) => {
            if (ICON_BLOCKS[dot]) {
                this.set(cx + ux * (start + column), y + rows.length - 1 - line, cz + uz * (start + column), ICON_BLOCKS[dot]);
            }
        }));
    }

    buildHouse(cx, cz) {
        this.fill(cx - 5, 1, cz - 5, cx + 5, 9, cz + 4, 'air');

        for (let x = cx - 4; x <= cx + 4; x++) {
            for (let z = cz - 3; z <= cz + 3; z++) {
                const isSide = Math.abs(x - cx) === 4;
                const isFront = Math.abs(z - cz) === 3;

                this.set(x, 0, z, 'quartz');

                if (isSide || isFront) {
                    this.fill(x, 1, z, x, 3, z, isSide && isFront ? 'pillar' : 'quartz');

                    if (! (isSide && isFront)) {
                        this.set(x, 2, z, 'glass');
                    }
                }
            }
        }

        this.fill(cx - 1, 1, cz - 3, cx + 1, 3, cz - 3, 'gold');
        this.fill(cx, 1, cz - 3, cx, 2, cz - 3, 'air');

        for (let rise = 0; rise <= 4; rise++) {
            for (let z = cz - 4; z <= cz + 4; z++) {
                this.stair(cx - 5 + rise, 4 + rise, z, 'quartz', 1, 0);
                this.stair(cx + 5 - rise, 4 + rise, z, 'quartz', -1, 0);

                if (Math.abs(z - cz) >= 3) {
                    this.fill(cx - 4 + rise, 4 + rise, z, cx + 4 - rise, 4 + rise, z, 'quartz');
                }
            }
        }

        this.fill(cx, 8, cz - 4, cx, 8, cz + 4, 'quartz');
    }

    buildTemple() {
        this.fill(-7, 1, -7, 7, 2, 7, 'quartz');

        GATES.forEach(({ dx, dz }) => {
            for (let side = -2; side <= 2; side++) {
                this.stair(dx * 8 - dz * side, 1, dz * 8 + dx * side, 'quartz', -dx, -dz);
                this.stair(dx * 7 - dz * side, 2, dz * 7 + dx * side, 'quartz', -dx, -dz);
            }
        });

        for (let x = -6; x <= 6; x++) {
            for (let z = -6; z <= 6; z++) {
                this.set(x, 2, z, x % 3 === 0 && z % 3 === 0 ? 'lamp' : 'chiseled');
            }
        }

        this.fill(-1, 1, -1, 1, 2, 1, 'iron');
        this.set(0, 2, 0, 'beacon');

        [[6, 6], [6, -6], [-6, 6], [-6, -6], [2, 6], [-2, 6], [2, -6], [-2, -6], [6, 2], [6, -2], [-6, 2], [-6, -2]]
            .forEach(([x, z]) => this.fill(x, 3, z, x, 9, z, 'pillar'));

        for (let x = -7; x <= 7; x++) {
            for (let z = -7; z <= 7; z++) {
                const far = Math.max(Math.abs(x), Math.abs(z));
                this.set(x, 10, z, far >= 6 ? 'nether_bricks' : 'smooth_quartz');
            }
        }

        this.fill(-1, 10, -1, 1, 10, 1, 'glass');

        for (let rise = 0; rise <= 6; rise++) {
            const half = 7 - rise;

            for (let z = -7; z <= 7; z++) {
                this.fill(-half + 1, 11 + rise, z, half - 1, 11 + rise, z, 'quartz');
                this.stair(-half, 11 + rise, z, 'quartz', 1, 0);
                this.stair(half, 11 + rise, z, 'quartz', -1, 0);
            }

            this.fill(0, 11 + rise, -1, 0, 11 + rise, 1, 'glass');
        }

        [-7, 7].forEach((z) => this.set(0, 15, z, 'lamp'));
        [[3, 0], [-3, 0], [0, 3], [0, -3]].forEach(([x, z]) => this.set(x, 3, z, 'chest'));
    }

    domeAt(distance) {
        return distance >= DOME_RADIUS ? 0 : Math.floor(DOME_CENTER + Math.sqrt(DOME_RADIUS ** 2 - distance ** 2));
    }

    buildDome() {
        for (let x = -RADIUS - 3; x <= RADIUS + 3; x++) {
            for (let z = -RADIUS - 3; z <= RADIUS + 3; z++) {
                const high = this.domeAt(Math.hypot(x, z));

                if (high <= WALL) {
                    this.set(x, WALL + 1, z, this.modulo(x, 4) === 0 && this.modulo(z, 4) === 0 ? 'lamp' : 'quartz');
                    continue;
                }

                const low = [[1, 0], [-1, 0], [0, 1], [0, -1]]
                    .reduce((lowest, [a, b]) => Math.min(lowest, Math.max(WALL + 1, this.domeAt(Math.hypot(x + a, z + b)))), high);

                this.fill(x, Math.min(high, low + 1), z, x, high, z, 'glass');
            }
        }
    }
}
