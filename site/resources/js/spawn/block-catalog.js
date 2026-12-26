const TILES = [
    'quartz', 'pillar', 'pillar_top', 'chiseled', 'lamp', 'glowstone', 'stone_bricks', 'nether_bricks',
    'grass_top', 'grass_side', 'dirt', 'leaves', 'log', 'planks', 'red_wool', 'gold',
    'iron', 'diamond', 'copper', 'emerald', 'lapis', 'coal', 'water', 'glass',
    'chest_side', 'chest_front', 'beacon', 'log_top', 'smooth_quartz', 'leaves_light', 'cloud', 'white',
];

const BLOCKS = [
    { name: 'air', clear: true },
    { name: 'quartz' },
    { name: 'smooth_quartz' },
    { name: 'pillar', top: 'pillar_top' },
    { name: 'chiseled' },
    { name: 'lamp', light: 15 },
    { name: 'glowstone', light: 15 },
    { name: 'stone_bricks' },
    { name: 'nether_bricks' },
    { name: 'grass', top: 'grass_top', side: 'grass_side', bottom: 'dirt' },
    { name: 'leaves' },
    { name: 'leaves_light' },
    { name: 'log', top: 'log_top' },
    { name: 'planks' },
    { name: 'red_wool' },
    { name: 'gold' },
    { name: 'iron' },
    { name: 'diamond' },
    { name: 'emerald' },
    { name: 'lapis' },
    { name: 'coal' },
    { name: 'water', light: 9 },
    { name: 'glass', clear: true, glass: true },
    { name: 'chest', side: 'chest_front', top: 'chest_side', light: 7 },
    { name: 'beacon', light: 15 },
];

export class BlockCatalog {
    static TILE_SIZE = 16;
    static COLUMNS = 8;
    static LAYERS = TILES.length;

    constructor() {
        this.ids = new Map(BLOCKS.map((block, id) => [block.name, id]));
        this.opaque = Uint8Array.from(BLOCKS, (block) => (block.clear ? 0 : 1));
        this.light = Uint8Array.from(BLOCKS, (block) => block.light ?? 0);
        this.glass = this.id('glass');
        this.faces = BLOCKS.map((block) => {
            const side = TILES.indexOf(block.side ?? block.name);
            const top = block.top ? TILES.indexOf(block.top) : side;
            const bottom = block.bottom ? TILES.indexOf(block.bottom) : top;

            return { side, top, bottom };
        });
    }

    id(name) {
        return this.ids.get(name);
    }
}
