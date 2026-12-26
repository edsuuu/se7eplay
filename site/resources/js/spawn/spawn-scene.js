import * as THREE from 'three';
import { BlockCatalog } from './block-catalog';
import { SpawnShaders } from './spawn-shaders';
import SpawnWorker from './spawn-worker?worker&inline';

const SUN = [0.5, 0.78, 0.376];

const PATH = [
    { position: [-15, 25, -37], target: [1, 17, 6] },
    { position: [-19, 17, -14], target: [2, 19, 24] },
    { position: [-9, 9, 15], target: [0, 20, 44] },
    { position: [0, 19.5, 34], target: [0, 20, 44] },
    { position: [0, 20.5, 42.6], target: [0, 20.5, 46] },
];

const BEAM_TINTS = { bronze: '#ff5555', prata: '#ffffff', ouro: '#ffaa00', diamante: '#55ffff' };

export class SpawnScene {
    constructor(stage) {
        this.stage = stage;
        this.canvas = stage.querySelector('canvas');
        this.catalog = new BlockCatalog();
        this.pointer = new THREE.Vector2();
        this.lean = new THREE.Vector2();
        this.night = this.isNight() ? 1 : 0;
        this.progress = 0;
        this.isOnScreen = true;
        this.frame = 0;
        this.positions = new THREE.CatmullRomCurve3(PATH.map(({ position }) => new THREE.Vector3(...position)));
        this.targets = new THREE.CatmullRomCurve3(PATH.map(({ target }) => new THREE.Vector3(...target)));
    }

    async start() {
        const [meshes, texture] = await Promise.all([this.buildMeshes(), this.loadBlocks()]);

        this.renderer = new THREE.WebGLRenderer({ canvas: this.canvas, antialias: true, powerPreference: 'low-power' });
        this.renderer.outputColorSpace = THREE.LinearSRGBColorSpace;
        this.scene = new THREE.Scene();
        this.camera = new THREE.PerspectiveCamera(62, 1, 0.1, 600);
        this.uniforms = {
            blocks: { value: texture },
            night: { value: this.night },
            time: { value: 0 },
            water: { value: this.catalog.faces[this.catalog.id('water')].side },
            haze: { value: new THREE.Color() },
        };
        this.addSky();
        this.addWorld(meshes);
        this.addBeam();
        this.listen();
        this.resize();
        this.canvas.addEventListener('webglcontextlost', () => {
            this.stage.removeAttribute('data-ready');
            this.stage.dataset.failed = '';
            cancelAnimationFrame(this.frame);
            this.frame = -1;
        });
        this.stage.dataset.ready = '';
    }

    isNight() {
        return document.documentElement.classList.contains('dark');
    }

    buildMeshes() {
        return new Promise((resolve, reject) => {
            const worker = new SpawnWorker();
            worker.onmessage = ({ data }) => {
                worker.terminate();
                resolve(data);
            };
            worker.onerror = (error) => {
                worker.terminate();
                reject(error);
            };
            worker.postMessage({ sun: SUN });
        });
    }

    async loadBlocks() {
        const image = new Image();
        image.src = this.stage.dataset.blocks;
        await image.decode();

        const size = BlockCatalog.TILE_SIZE;
        const surface = document.createElement('canvas');
        surface.width = image.width;
        surface.height = image.height;

        const context = surface.getContext('2d', { willReadFrequently: true });
        context.drawImage(image, 0, 0);

        const pixels = new Uint8Array(size * size * 4 * BlockCatalog.LAYERS);

        for (let layer = 0; layer < BlockCatalog.LAYERS; layer++) {
            const left = (layer % BlockCatalog.COLUMNS) * size;
            const top = Math.floor(layer / BlockCatalog.COLUMNS) * size;

            for (let row = 0; row < size; row++) {
                const line = context.getImageData(left, top + size - 1 - row, size, 1).data;
                pixels.set(line, (layer * size + row) * size * 4);
            }
        }

        const texture = new THREE.DataArrayTexture(pixels, size, size, BlockCatalog.LAYERS);
        texture.magFilter = THREE.NearestFilter;
        texture.minFilter = THREE.LinearMipmapLinearFilter;
        texture.generateMipmaps = true;
        texture.anisotropy = 8;
        texture.needsUpdate = true;

        return texture;
    }

    addSky() {
        const sky = new THREE.Mesh(new THREE.BoxGeometry(2, 2, 2), new THREE.ShaderMaterial({
            glslVersion: THREE.GLSL3,
            vertexShader: SpawnShaders.SKY_VERTEX,
            fragmentShader: SpawnShaders.SKY_FRAGMENT,
            uniforms: this.uniforms,
            side: THREE.BackSide,
            depthWrite: false,
        }));
        sky.frustumCulled = false;
        sky.renderOrder = -1;
        this.scene.add(sky);
    }

    addWorld({ solid, glass }) {
        this.scene.add(new THREE.Mesh(this.geometry(solid), this.material({})));
        this.scene.add(new THREE.Mesh(this.geometry(glass), this.material({ transparent: true, depthWrite: false })));
    }

    material(options) {
        return new THREE.ShaderMaterial({
            glslVersion: THREE.GLSL3,
            vertexShader: SpawnShaders.WORLD_VERTEX,
            fragmentShader: SpawnShaders.WORLD_FRAGMENT,
            uniforms: this.uniforms,
            ...options,
        });
    }

    geometry({ positions, uvs, layers, shades, count }) {
        const indices = new Uint32Array(count * 6);

        for (let face = 0; face < count; face++) {
            const first = face * 4;
            indices.set([first, first + 1, first + 2, first, first + 2, first + 3], face * 6);
        }

        const geometry = new THREE.BufferGeometry();
        geometry.setAttribute('position', new THREE.BufferAttribute(positions, 3));
        geometry.setAttribute('uv', new THREE.BufferAttribute(uvs, 2));
        geometry.setAttribute('layer', new THREE.BufferAttribute(layers, 1));
        geometry.setAttribute('shade', new THREE.BufferAttribute(shades, 4, true));
        geometry.setIndex(new THREE.BufferAttribute(indices, 1));

        return geometry;
    }

    addBeam() {
        this.tint = { value: new THREE.Color('#ffffff') };
        this.wantedTint = new THREE.Color('#ffffff');
        [[0.35, 0.85], [0.8, 0.22]].forEach(([width, strength]) => {
            const geometry = new THREE.BoxGeometry(width, 220, width);
            geometry.translate(0.5, 113, 0.5);
            this.scene.add(new THREE.Mesh(geometry, new THREE.ShaderMaterial({
                glslVersion: THREE.GLSL3,
                vertexShader: SpawnShaders.BEAM_VERTEX,
                fragmentShader: SpawnShaders.BEAM_FRAGMENT,
                uniforms: { tint: this.tint, strength: { value: strength }, time: this.uniforms.time },
                transparent: true,
                depthWrite: false,
                blending: THREE.AdditiveBlending,
            })));
        });
    }

    listen() {
        new ResizeObserver(() => this.resize()).observe(this.canvas);
        new IntersectionObserver(([entry]) => {
            this.isOnScreen = entry.isIntersecting;
            this.wake();
        }).observe(this.stage);
        document.addEventListener('visibilitychange', () => this.wake());
        window.addEventListener('pointermove', ({ clientX, clientY, pointerType }) => {
            if (pointerType === 'mouse') {
                this.pointer.set(clientX / innerWidth - 0.5, clientY / innerHeight - 0.5);
            }
        }, { passive: true });
        window.addEventListener('tier-selected', ({ detail }) => this.wantedTint.set(BEAM_TINTS[detail.tier] ?? '#ffffff'));
    }

    resize() {
        const { clientWidth, clientHeight } = this.canvas;

        if (clientWidth === 0 || clientHeight === 0) {
            return;
        }

        this.renderer.setPixelRatio(Math.min(devicePixelRatio, 1.5));
        this.renderer.setSize(clientWidth, clientHeight, false);
        this.width = clientWidth;
        this.height = clientHeight;
        this.isPortrait = clientWidth < clientHeight;
        this.camera.fov = this.isPortrait ? 78 : 62;
        this.wake();
    }

    wake() {
        if (this.frame === 0 && this.isOnScreen && ! document.hidden) {
            this.last = performance.now();
            this.frame = requestAnimationFrame((now) => this.tick(now));
        }
    }

    tick(now) {
        this.frame = 0;

        const elapsed = Math.min((now - this.last) / 1000, 0.1);
        this.last = now;
        this.uniforms.time.value += elapsed;
        this.update(elapsed);
        this.renderer.render(this.scene, this.camera);

        if (this.isOnScreen && ! document.hidden) {
            this.frame = requestAnimationFrame((next) => this.tick(next));
        }
    }

    update(elapsed) {
        const ease = 1 - Math.exp(-elapsed * 6);
        const { top, height } = this.stage.getBoundingClientRect();
        const wanted = THREE.MathUtils.clamp(-top / Math.max(height - innerHeight, 1), 0, 1);

        this.progress += (wanted - this.progress) * ease;
        this.night += ((this.isNight() ? 1 : 0) - this.night) * (1 - Math.exp(-elapsed * 2.2));
        this.lean.lerp(this.pointer, ease * 0.5);
        this.tint.value.lerp(this.wantedTint, ease * 0.5);
        this.uniforms.night.value = this.night;
        this.uniforms.haze.value.setRGB(
            THREE.MathUtils.lerp(0.62, 0.02, this.night),
            THREE.MathUtils.lerp(0.74, 0.02, this.night),
            THREE.MathUtils.lerp(0.95, 0.06, this.night),
        );
        this.placeCamera();
    }

    placeCamera() {
        const drift = (1 - this.progress) ** 2;
        const time = this.uniforms.time.value;

        this.positions.getPoint(this.progress, this.camera.position);
        this.camera.position.x += (Math.sin(time * 0.12) * 5 + this.lean.x * 6) * drift;
        this.camera.position.y += (Math.sin(time * 0.17) * 1.2 - this.lean.y * 4) * drift;
        this.camera.lookAt(this.targets.getPoint(this.progress));
        this.camera.setViewOffset(this.width, this.height, this.isPortrait ? 0 : -0.15 * this.width * drift, this.isPortrait ? 0.1 * this.height * drift : 0, this.width, this.height);
    }
}
