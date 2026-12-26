import { SpawnWorld } from './spawn-world';

const FACES = [
    { normal: [1, 0, 0], u: [0, 0, -1], v: [0, 1, 0], origin: [1, 0, 1], shade: 0.8, tile: 'side' },
    { normal: [-1, 0, 0], u: [0, 0, 1], v: [0, 1, 0], origin: [0, 0, 0], shade: 0.8, tile: 'side' },
    { normal: [0, 1, 0], u: [1, 0, 0], v: [0, 0, -1], origin: [0, 1, 1], shade: 1, tile: 'top' },
    { normal: [0, -1, 0], u: [1, 0, 0], v: [0, 0, 1], origin: [0, 0, 0], shade: 0.55, tile: 'bottom' },
    { normal: [0, 0, 1], u: [1, 0, 0], v: [0, 1, 0], origin: [0, 0, 1], shade: 0.9, tile: 'side' },
    { normal: [0, 0, -1], u: [-1, 0, 0], v: [0, 1, 0], origin: [1, 0, 0], shade: 0.9, tile: 'side' },
];

const CORNERS = [[0, 0], [1, 0], [1, 1], [0, 1]];
const SHADOW_STEP = 0.75;

export class SpawnMesher {
    constructor(world, catalog, sun) {
        this.world = world;
        this.catalog = catalog;
        this.sun = sun;
        this.light = new Uint8Array(world.cells.length);
        this.visible = new Uint8Array(world.cells.length);
    }

    build() {
        this.spreadLight();
        this.markVisible();

        const solid = this.emptyMesh();
        const glass = this.emptyMesh();
        const { EDGE, HEIGHT } = SpawnWorld;

        for (let y = 0; y < HEIGHT; y++) {
            for (let z = -EDGE; z <= EDGE; z++) {
                for (let x = -EDGE; x <= EDGE; x++) {
                    const block = this.world.get(x, y, z);

                    if (block !== 0) {
                        this.addBlock(block === this.catalog.glass ? glass : solid, block, x, y, z);
                    }
                }
            }
        }

        this.world.stairs.forEach((stair) => this.addStair(solid, stair));

        return { solid, glass };
    }

    emptyMesh() {
        return { positions: [], uvs: [], layers: [], shades: [], count: 0 };
    }

    spreadLight() {
        const queue = [];

        this.world.cells.forEach((block, index) => {
            if (this.catalog.light[block] > 0) {
                this.light[index] = this.catalog.light[block];
                queue.push(index);
            }
        });

        this.flood(queue, (index, next) => {
            const level = this.light[index] - 1;

            if (level <= this.light[next] || this.catalog.opaque[this.world.cells[next]]) {
                return false;
            }

            this.light[next] = level;

            return true;
        });
    }

    markVisible() {
        const start = this.world.index(0, 25, 0);
        this.visible[start] = 1;

        this.flood([start], (index, next) => {
            if (this.visible[next] || this.world.cells[next] !== 0) {
                return false;
            }

            this.visible[next] = 1;

            return true;
        });
    }

    flood(queue, accept) {
        const { SIZE, HEIGHT } = SpawnWorld;
        const plane = SIZE * SIZE;

        for (let head = 0; head < queue.length; head++) {
            const index = queue[head];
            const x = index % SIZE;
            const z = Math.floor(index / SIZE) % SIZE;
            const y = Math.floor(index / plane);
            const visit = (isInside, next) => {
                if (isInside && accept(index, next)) {
                    queue.push(next);
                }
            };

            visit(x > 0, index - 1);
            visit(x < SIZE - 1, index + 1);
            visit(z > 0, index - SIZE);
            visit(z < SIZE - 1, index + SIZE);
            visit(y > 0, index - plane);
            visit(y < HEIGHT - 1, index + plane);
        }
    }

    addBlock(mesh, block, x, y, z) {
        FACES.forEach((face) => {
            const [nx, ny, nz] = face.normal;

            if (this.world.inside(x + nx, y + ny, z + nz) && this.visible[this.world.index(x + nx, y + ny, z + nz)]) {
                this.addFace(mesh, block, face, [x, y, z], [0, 0, 0], [1, 1, 1]);
            }
        });
    }

    addStair(mesh, { x, y, z, block, dx, dz }) {
        const from = [dx > 0 ? 0.5 : 0, 0.5, dz > 0 ? 0.5 : 0];
        const size = [dx === 0 ? 1 : 0.5, 0.5, dz === 0 ? 1 : 0.5];

        FACES.forEach((face) => {
            this.addFace(mesh, block, face, [x, y, z], [0, 0, 0], [1, 0.5, 1]);
            this.addFace(mesh, block, face, [x, y, z], from, size);
        });
    }

    addFace(mesh, block, face, cell, from, size) {
        const { normal, u, v, origin, shade, tile } = face;
        const layer = this.catalog.faces[block][tile];
        const isLit = this.catalog.light[block] > 8;

        CORNERS.forEach(([cu, cv]) => {
            const local = [0, 1, 2].map((axis) => origin[axis] + u[axis] * cu + v[axis] * cv);
            const point = local.map((value, axis) => cell[axis] + from[axis] + value * size[axis]);
            const { occlusion, light } = this.cornerLight(cell, face, cu, cv);
            const width = Math.abs(u[0]) * size[0] + Math.abs(u[1]) * size[1] + Math.abs(u[2]) * size[2];
            const height = Math.abs(v[0]) * size[0] + Math.abs(v[1]) * size[1] + Math.abs(v[2]) * size[2];

            mesh.positions.push(...point);
            mesh.uvs.push(cu * width, cv * height);
            mesh.layers.push(layer);
            mesh.shades.push(
                Math.round(shade * occlusion * 255),
                Math.round(light * 17),
                Math.round(this.sunAt(point, face) * 255),
                isLit ? 255 : 0,
            );
        });
        mesh.count++;
    }

    cornerLight([x, y, z], { normal, u, v }, cu, cv) {
        const su = cu * 2 - 1;
        const sv = cv * 2 - 1;
        let blocked = 0;
        let light = 0;
        let open = 0;

        [[0, 0], [su, 0], [0, sv], [su, sv]].forEach(([a, b]) => {
            const px = x + normal[0] + u[0] * a + v[0] * b;
            const py = y + normal[1] + u[1] * a + v[1] * b;
            const pz = z + normal[2] + u[2] * a + v[2] * b;

            if (this.catalog.opaque[this.world.get(px, py, pz)]) {
                blocked++;

                return;
            }

            if (this.world.inside(px, py, pz)) {
                light += this.light[this.world.index(px, py, pz)];
            }

            open++;
        });

        return { occlusion: 1 - blocked * 0.17, light: open === 0 ? 0 : light / open };
    }

    sunAt(point, { normal }) {
        const facing = normal[0] * this.sun[0] + normal[1] * this.sun[1] + normal[2] * this.sun[2];

        if (facing <= 0) {
            return 0;
        }

        let [x, y, z] = point.map((value, axis) => value + normal[axis] * 0.05 + this.sun[axis] * 0.02);

        while (y < SpawnWorld.HEIGHT) {
            if (this.catalog.opaque[this.world.get(Math.floor(x), Math.floor(y), Math.floor(z))]) {
                return 0;
            }

            x += this.sun[0] * SHADOW_STEP;
            y += this.sun[1] * SHADOW_STEP;
            z += this.sun[2] * SHADOW_STEP;
        }

        return facing;
    }
}
