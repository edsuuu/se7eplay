import { BlockCatalog } from './block-catalog';
import { SpawnMesher } from './spawn-mesher';
import { SpawnWorld } from './spawn-world';

self.onmessage = ({ data }) => {
    const catalog = new BlockCatalog();
    const meshes = new SpawnMesher(new SpawnWorld(catalog), catalog, data.sun).build();
    const packed = Object.fromEntries(Object.entries(meshes).map(([name, mesh]) => [name, {
        positions: new Float32Array(mesh.positions),
        uvs: new Float32Array(mesh.uvs),
        layers: new Uint8Array(mesh.layers),
        shades: new Uint8Array(mesh.shades),
        count: mesh.count,
    }]));

    self.postMessage(packed, Object.values(packed).flatMap((mesh) => [mesh.positions.buffer, mesh.uvs.buffer, mesh.layers.buffer, mesh.shades.buffer]));
};
