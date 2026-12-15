/* =========================================================================
   cart.js - the catalog's +/- steppers, the header cart badge, and the
   mini-cart panel, all kept in sync with the session cart via AJAX instead
   of a full page reload.

   Every write sends the CSRF token read from the layout's <meta> tags. When
   the server rejects a request (expired session, missing token) the badge is
   left alone and a visible alert tells the person to reload.
   ========================================================================= */

(function () {
    'use strict';

    var OPEN_CLASS = 'is-open';
    var BODY_OPEN_CLASS = 'has-drawer-open';

    // Mirrors the server-rendered badge. It is what tells an "add" apart from
    // a "first add": the panel only opens on the 0 -> 1 transition, so it has
    // to know what the count was *before* the response came back.
    var itemCount = 0;

    var drawer = null;
    var overlay = null;
    var lastFocused = null;

    var priceFormat = new Intl.NumberFormat('es-AR', {
        minimumFractionDigits: 2,
        maximumFractionDigits: 2
    });

    document.addEventListener('DOMContentLoaded', function () {
        itemCount = readBadgeCount();
        setUpDrawer();

        var steppers = document.querySelectorAll('.product-card__stepper');

        Array.prototype.forEach.call(steppers, function (stepper) {
            var productId = stepper.getAttribute('data-product-id');
            var countEl = stepper.querySelector('.stepper__count');
            var minusBtn = stepper.querySelector('.stepper__btn--minus');
            var plusBtn = stepper.querySelector('.stepper__btn--plus');

            minusBtn.addEventListener('click', function () {
                callCart(productId, 'decrement', countEl);
            });
            plusBtn.addEventListener('click', function () {
                callCart(productId, 'increment', countEl);
            });
        });
    });

    function callCart(productId, action, countEl) {
        var countBefore = itemCount;

        fetch('/api/pasteleria/cart/items/' + productId + '/' + action, {
            method: 'POST',
            credentials: 'same-origin',
            headers: csrfHeaders()
        })
            .then(function (response) {
                if (!response.ok) {
                    throw new Error('HTTP ' + response.status);
                }
                return response.json();
            })
            .then(function (cart) {
                updateCount(cart, productId, countEl);
                updateBadge(cart);

                if (action === 'increment' && countBefore === 0 && itemCount > 0) {
                    openDrawer(cart);
                    return;
                }
                // Steppers stay usable behind the panel, so a cart already on
                // screen has to follow along.
                if (isDrawerOpen()) {
                    renderDrawer(cart);
                }
            })
            .catch(function (error) {
                console.error('Cart update failed:', error);
                showCartError();
            });
    }

    // A missing <meta> sends no header on purpose: the server answers 403 and
    // the alert below shows, instead of the failure being silent.
    function csrfHeaders() {
        var token = document.querySelector('meta[name="_csrf"]');
        var header = document.querySelector('meta[name="_csrf_header"]');
        var headers = {};
        if (token && header) {
            headers[header.getAttribute('content')] = token.getAttribute('content');
        }
        return headers;
    }

    function showCartError() {
        var main = document.querySelector('main');
        if (!main || main.querySelector('.page-alert--error')) {
            return;
        }
        var alert = document.createElement('div');
        alert.className = 'page-alert page-alert--error';
        alert.setAttribute('role', 'alert');
        alert.textContent = 'No se pudo actualizar el carrito. Recarga la página e inténtalo de nuevo.';
        main.insertBefore(alert, main.firstChild);
    }

    function updateCount(cart, productId, countEl) {
        var item = findItem(cart, productId);
        countEl.textContent = item ? item.quantityDTO : 0;
    }

    function findItem(cart, productId) {
        var items = cart.itemsDTO || [];
        for (var i = 0; i < items.length; i++) {
            if (String(items[i].productDTO.idProductDTO) === String(productId)) {
                return items[i];
            }
        }
        return null;
    }

    function countItems(cart) {
        var items = cart.itemsDTO || [];
        var total = 0;
        for (var i = 0; i < items.length; i++) {
            total += items[i].quantityDTO;
        }
        return total;
    }

    function readBadgeCount() {
        var badge = document.querySelector('.cart-badge');
        if (!badge) {
            return 0;
        }
        var parsed = parseInt(badge.textContent, 10);
        return isNaN(parsed) ? 0 : parsed;
    }

    function updateBadge(cart) {
        var total = countItems(cart);
        itemCount = total;

        var badge = document.querySelector('.cart-badge');

        if (total === 0) {
            if (badge) {
                badge.remove();
            }
            return;
        }

        if (badge) {
            badge.textContent = total;
            return;
        }

        // th:if means the badge is missing from the DOM entirely when the cart
        // was empty on page load - it has to be created, not just updated.
        var cartLink = document.querySelector('.nav__link--cart');
        if (!cartLink) {
            return;
        }
        var newBadge = document.createElement('span');
        newBadge.className = 'cart-badge';
        newBadge.textContent = total;
        cartLink.appendChild(newBadge);
    }

    /* ---------------------------- mini-cart ----------------------------- */

    function setUpDrawer() {
        drawer = document.querySelector('[data-cart-drawer]');
        overlay = document.querySelector('[data-cart-drawer-overlay]');

        // Pages that never add products without a reload don't include the
        // fragment; everything below is skipped rather than guarded per call.
        if (!drawer) {
            return;
        }

        var closers = drawer.querySelectorAll('[data-cart-drawer-close]');
        Array.prototype.forEach.call(closers, function (closer) {
            closer.addEventListener('click', closeDrawer);
        });

        if (overlay) {
            overlay.addEventListener('click', closeDrawer);
        }

        document.addEventListener('keydown', function (event) {
            if (event.key === 'Escape' && isDrawerOpen()) {
                closeDrawer();
            }
        });
    }

    function isDrawerOpen() {
        return drawer !== null && drawer.classList.contains(OPEN_CLASS);
    }

    function openDrawer(cart) {
        if (!drawer) {
            return;
        }

        renderDrawer(cart);

        // The + button that opened the panel gets the focus back on close,
        // so keyboard users don't get dropped at the top of the page.
        lastFocused = document.activeElement;

        drawer.classList.add(OPEN_CLASS);
        drawer.setAttribute('aria-hidden', 'false');
        if (overlay) {
            overlay.classList.add(OPEN_CLASS);
        }
        document.body.classList.add(BODY_OPEN_CLASS);

        var closeBtn = drawer.querySelector('.cart-drawer__close');
        if (closeBtn) {
            closeBtn.focus();
        }
    }

    function closeDrawer() {
        if (!drawer) {
            return;
        }

        drawer.classList.remove(OPEN_CLASS);
        drawer.setAttribute('aria-hidden', 'true');
        if (overlay) {
            overlay.classList.remove(OPEN_CLASS);
        }
        document.body.classList.remove(BODY_OPEN_CLASS);

        if (lastFocused && typeof lastFocused.focus === 'function') {
            lastFocused.focus();
        }
        lastFocused = null;
    }

    function renderDrawer(cart) {
        var list = drawer.querySelector('[data-cart-drawer-list]');
        var totalEl = drawer.querySelector('[data-cart-drawer-total]');
        var items = cart.itemsDTO || [];

        list.textContent = '';

        if (items.length === 0) {
            var empty = document.createElement('li');
            empty.className = 'cart-drawer__empty';
            empty.textContent = 'Tu carrito está vacío.';
            list.appendChild(empty);
        } else {
            items.forEach(function (item) {
                list.appendChild(buildLine(item));
            });
        }

        totalEl.textContent = money(cart.totalDTO);
    }

    // Built node by node rather than with innerHTML: product names come from
    // the database, and textContent leaves nothing for markup to do.
    function buildLine(item) {
        var product = item.productDTO;

        var line = document.createElement('li');
        line.className = 'cart-drawer__line';

        line.appendChild(buildThumb(product));

        var info = document.createElement('div');

        var name = document.createElement('p');
        name.className = 'cart-drawer__name';
        name.textContent = product.prodNameDTO;
        info.appendChild(name);

        var qty = document.createElement('p');
        qty.className = 'cart-drawer__qty';
        qty.textContent = item.quantityDTO + ' × ' + money(product.prodPriceDTO);
        info.appendChild(qty);

        line.appendChild(info);

        var subtotal = document.createElement('span');
        subtotal.className = 'cart-drawer__subtotal';
        subtotal.textContent = money(item.subtotalDTO);
        line.appendChild(subtotal);

        return line;
    }

    function buildThumb(product) {
        var thumb = document.createElement('span');
        thumb.className = 'cart-drawer__thumb';

        var images = product.imagesDTO || [];
        if (images.length > 0) {
            var img = document.createElement('img');
            img.src = images[0];
            img.alt = product.prodNameDTO;
            thumb.appendChild(img);
            return thumb;
        }

        // Same fallback the catalog card uses when a product has no photo.
        thumb.textContent = (product.prodNameDTO || '?').charAt(0);
        thumb.setAttribute('aria-hidden', 'true');
        return thumb;
    }

    function money(value) {
        return '$ ' + priceFormat.format(value || 0);
    }
})();
