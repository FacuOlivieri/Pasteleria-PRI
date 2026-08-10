/* =========================================================================
   cart.js - the catalog's +/- steppers and the header cart badge, both kept
   in sync with the session cart via AJAX instead of a full page reload.

   No CSRF token is sent: this project has no Spring Security / CSRF filter
   configured anywhere, so there is nothing to integrate with here.
   ========================================================================= */

(function () {
    'use strict';

    document.addEventListener('DOMContentLoaded', function () {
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
        fetch('/api/pasteleria/cart/items/' + productId + '/' + action, {
            method: 'POST',
            credentials: 'same-origin'
        })
            .then(function (response) {
                return response.json();
            })
            .then(function (cart) {
                updateCount(cart, productId, countEl);
                updateBadge(cart);
            })
            .catch(function (error) {
                console.error('Cart update failed:', error);
            });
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

    function updateBadge(cart) {
        var items = cart.itemsDTO || [];
        var total = 0;
        for (var i = 0; i < items.length; i++) {
            total += items[i].quantityDTO;
        }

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
})();
