export class Flight {
    constructor(track) {
        this.track = track;
        this.stage = track.querySelector('.stage');
        this.canvas = this.stage.querySelector('canvas');
        this.context = this.canvas.getContext('2d', { alpha: false });
        this.count = Number(this.stage.dataset.frames);
        this.portrait = matchMedia('(orientation: portrait)');
        this.night = matchMedia('(prefers-color-scheme: dark)');
        this.frames = [];
        this.current = 0;
    }

    start() {
        if (navigator.connection?.saveData) {
            return;
        }

        addEventListener('scroll', () => this.draw(), { passive: true });
        addEventListener('resize', () => this.draw(), { passive: true });
        this.portrait.addEventListener('change', () => this.load());
        this.night.addEventListener('change', () => this.load());

        if (document.readyState === 'complete') {
            this.load();
            return;
        }

        addEventListener('load', () => this.load(), { once: true });
    }

    load() {
        const folder = `${this.night.matches ? 'noite' : 'dia'}-${this.portrait.matches ? 'retrato' : 'paisagem'}`;
        const order = Array.from({ length: this.count - 1 }, (_, index) => index + 1).sort((left, right) => left % 4 - right % 4 || left - right);

        this.frames = [];
        this.draw();

        for (let lane = 0; lane < 4; lane++) {
            this.fetch(this.frames, folder, order);
        }
    }

    async fetch(frames, folder, order) {
        while (order.length > 0 && frames === this.frames) {
            const index = order.shift();
            const image = new Image();
            image.src = `media/frames/${folder}/${String(index).padStart(2, '0')}.webp`;
            await image.decode().then(() => {
                frames[index] = image;
                this.draw();
            }, () => null);
        }
    }

    draw() {
        const { top, height } = this.track.getBoundingClientRect();
        const progress = Math.min(Math.max(-top / (height - innerHeight), 0), 1);
        const index = this.frames.findLastIndex((image, position) => image && position <= Math.round(progress * (this.count - 1)));

        if (index === this.current) {
            return;
        }

        this.current = index;
        this.canvas.hidden = index < 1;

        if (index < 1) {
            return;
        }

        const image = this.frames[index];

        if (this.canvas.width !== image.naturalWidth || this.canvas.height !== image.naturalHeight) {
            this.canvas.width = image.naturalWidth;
            this.canvas.height = image.naturalHeight;
        }

        this.context.drawImage(image, 0, 0);
    }
}
