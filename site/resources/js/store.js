import { SpawnScene } from './spawn/spawn-scene';

const stage = document.querySelector('[data-spawn]');

if (stage && ! matchMedia('(prefers-reduced-motion: reduce)').matches) {
    new SpawnScene(stage).start().catch((error) => {
        stage.dataset.failed = '';
        console.warn('Cena do spawn indisponível', error);
    });
}
