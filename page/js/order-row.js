export class OrderRow {
    static STATUSES = ['paid', 'delivering', 'delivered'];
    static STEP_TIME = 900;

    constructor(section) {
        this.row = section.querySelector('[data-order]');
        this.status = section.querySelector('[data-cell=status]');
        this.delivered = section.querySelector('[data-cell=delivered]');
        this.deliveredAt = this.delivered.textContent;
        this.steps = section.querySelectorAll('[data-steps] li');
        this.button = section.querySelector('[data-repeat]');
        this.timer = 0;
    }

    start() {
        this.button.hidden = false;
        this.button.addEventListener('click', () => {
            this.status.setAttribute('aria-live', 'polite');
            this.show(0);
        });

        const observer = new IntersectionObserver(([entry]) => {
            if (entry.isIntersecting) {
                observer.disconnect();
                this.show(0);
            }
        }, { threshold: 1 });
        observer.observe(this.row);
    }

    show(step) {
        clearTimeout(this.timer);

        const isLast = step === OrderRow.STATUSES.length - 1;
        this.row.dataset.status = OrderRow.STATUSES[step];
        this.status.textContent = OrderRow.STATUSES[step];
        this.delivered.textContent = isLast ? this.deliveredAt : 'NULL';
        this.steps.forEach((item, index) => item.toggleAttribute('data-current', index === step));

        if (! isLast) {
            this.timer = setTimeout(() => this.show(step + 1), OrderRow.STEP_TIME);
        }
    }
}
