export class SignWriter {
    static COLUMN_TIME = 25;

    constructor(signs) {
        this.writings = new Map([...signs].map((sign) => [sign, this.prepare(sign.querySelector('img'))]));
    }

    prepare(image) {
        const columns = Number(getComputedStyle(image).getPropertyValue('--columns'));
        const writing = image.animate(
            [{ clipPath: 'inset(0 100% 0 0)' }, { clipPath: 'inset(0 0 0 0)' }],
            { duration: columns * SignWriter.COLUMN_TIME, easing: `steps(${columns})`, fill: 'backwards' },
        );
        writing.pause();

        return writing;
    }

    start() {
        const observer = new IntersectionObserver((entries) => {
            for (const { isIntersecting, target } of entries) {
                if (isIntersecting) {
                    observer.unobserve(target);
                    this.writings.get(target).play();
                }
            }
        }, { threshold: 0.4 });

        this.writings.forEach((_, sign) => observer.observe(sign));
    }
}
