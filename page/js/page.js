import { Flight } from './flight.js';
import { OrderRow } from './order-row.js';
import { SignWriter } from './sign-writer.js';

if (! matchMedia('(prefers-reduced-motion: reduce)').matches) {
    new Flight(document.querySelector('.flight')).start();
    new SignWriter(document.querySelectorAll('.sign')).start();
    new OrderRow(document.querySelector('.order')).start();
}
